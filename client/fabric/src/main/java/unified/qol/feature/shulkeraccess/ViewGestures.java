package unified.qol.feature.shulkeraccess;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.client.era.ClientEra;
import unified.protocol.shulker.ShulkerAccessLimits;
import unified.protocol.shulker.ShulkerAmount;
import unified.protocol.shulker.ShulkerOp;
import unified.qol.core.era.SlotLookup;
import unified.qol.core.gui.ContainerViews;
import unified.qol.core.gui.InventoryGestureSettings;
import unified.qol.core.gui.WheelAccumulator;
import unified.qol.mixin.ContainerScreenSlotsAccessor;

/**
 * Inventory gestures over a Shulker Box shown by Inventory Tabs (inventory-tabs-v1.md SA3.3 and SA3.4,
 * mouse-tweaks-v1.md §16 and §17), carried out by this feature's existing transaction engine. Mouse Tweaks' drags and
 * wheel, and vanilla's double-click collection, each become a queue of <em>intents</em>: a kind of step and its
 * target (a box cell, or a player storage slot of the parent menu). An intent becomes a Shulker Access request (or one
 * vanilla click on a player slot) only when it is sent, planned from what the client has synchronized at that moment.
 * Nothing ever addresses the hidden parent storage and no box cell is a vanilla parent click.
 *
 * <p><b>Scheduling (SA3.4, Q-SA33-2).</b> One request at a time, as everywhere in Shulker Access. A request is built
 * only under a revision of the current state: the one the last confirmed write or observation returned, as long as
 * the menu is still at the state that answer left it in. When it is not (this gesture's own vanilla click on a player
 * slot, or an ordinary vanilla update of a player slot), the gesture asks the server for a fresh observation and
 * builds its next step under it. A request already built and sent is never resent, re-aimed or replayed: a refusal of
 * any kind (STALE included), an unknown outcome or a fault stops the gesture, discards what is left and says so. So does
 * any change the gesture cannot attribute to itself: another player's change to the box, a different box in the
 * source slot, a closed or changed menu, lost access. Steps keep addressing the box the gesture started on, whichever
 * tab is selected later. The queue holds at most {@link #MAX_QUEUE} intents and at most {@link #MAX_OBSERVATIONS}
 * fresh observations per gesture; the server's own budget still applies to every frame.
 *
 * <p><b>Wheel (SA3.4, Q-SA33-1).</b> With the negotiated single-item transfer, each whole wheel step moves exactly one
 * item between the hovered stack and the other side (box ↔ the player's 36 storage slots), in Mouse Tweaks' direction
 * and search order. Without it the wheel is refused with the view's notice.
 */
final class ViewGestures {
    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified/shulker_access");
    private static final int LEFT = InputConstants.MOUSE_BUTTON_LEFT;
    private static final int RIGHT = InputConstants.MOUSE_BUTTON_RIGHT;
    /** The longest queue: a drag over every cell and player slot, then more visits are skipped. */
    static final int MAX_QUEUE = 64;
    /** Fresh observations one gesture may ask for (one per vanilla click or player-slot update it meets). */
    static final int MAX_OBSERVATIONS = 32;
    /**
     * SA4.1 backpressure [Approved 2026-12-19, PO]: an explicit {@code BUSY} answer (the server refused the frame before
     * reading it: nothing was applied and the token was not used) does not end the gesture. The same step is planned
     * again after a bounded backoff, from what the client shows then, under the same intent checks as any step; it is
     * never the old frame resent. At most {@link #MAX_STEP_BUSY} {@code BUSY} answers per step and
     * {@link #MAX_RECOVERIES} per gesture; then the gesture stops. Every other answer still stops it as before.
     */
    static final int MAX_STEP_BUSY = 4;
    static final int MAX_RECOVERIES = 16;
    /** Backoff before the n-th retry of one step: one, two, four, then eight server ticks. */
    private static final long[] BACKOFF_NANOS = {50_000_000L, 100_000_000L, 200_000_000L, 400_000_000L};
    /** Vanilla's double-click window (MouseHandler, 250 ms on the same screen with the same button). */
    static final long DOUBLE_CLICK_NANOS = 250_000_000L;

    private enum Mode {
        NONE, RIGHT_DRAG, COLLECT_PENDING, COLLECT, SHIFT_COLLECT_PENDING, SHIFT_COLLECT, SHIFT_DRAG,
        /** A left press with a cursor stack on a cell: placed on release, like vanilla's single-slot drag (SA3.4). */
        PLACE_PENDING,
        /** That press dragged onto another target without the negotiated even split: refused (SA3.4). */
        SPLIT_REFUSED,
        /** SA3.5: that press dragged over several targets under the negotiated even split: one atomic spread. */
        SPREAD,
        STOPPED
    }

    private enum Kind {
        /** Right-drag: one item from the cursor into the target. */
        PLACE_ONE,
        /** Left-drag collection and double-click collection: the target's matching stack into the cursor. */
        COLLECT,
        /** Shift-drag: the target's stack to the other side (box ↔ player inventory). */
        QUICK_MOVE,
        /** A collection press released without a drag: the plain left click. */
        PLAIN_LEFT,
        /** Wheel push: one item from the target to the other side. */
        PUSH_ONE,
        /** Wheel pull: one matching item from the other side into the target. */
        PULL_ONE,
        /** Vanilla double-click: expands, when it runs, into COLLECT steps in vanilla's order. */
        DOUBLE_COLLECT,
        /** Vanilla Shift + double-click: expands into QUICK_MOVE steps for every matching stack of the same side. */
        SHIFT_DOUBLE,
        /** SA3.5 even split over box cells (and player slots): one SA_SPREAD, all of it or nothing. */
        SPREAD,
        /** SA3.5 even split over player slots only: vanilla's own quick-craft clicks on visible player slots. */
        SPREAD_VANILLA,
        /** SA4.1, SA5: one single click or key on a box or its cell, with its own operation. */
        CLICK
    }

    /** A box cell (cell ≥ 0) or a player slot of the parent menu. */
    private record Target(int cell, Slot slot) {
        boolean box() {
            return cell >= 0;
        }
    }

    /**
     * {@code match}: the target must hold the cursor's item (Shift + collection). {@code item}: the target must hold
     * this item (Shift + double-click), or null. {@code intended} (Q-SA34-1): the item this step was meant to move when
     * the player made it: the cursor's for steps that place or collect into the cursor, the target's for steps that
     * move the target's stack. A step rebuilt later never moves anything else. {@code set}: a spread's destinations.
     */
    private record Step(Kind kind, Target target, boolean match, ItemStack item, ItemStack intended, List<Target> set,
            Click click) {
        Step(Kind kind, Target target, boolean match, ItemStack item, ItemStack intended) {
            this(kind, target, match, item, intended, null, null);
        }

        Step(Kind kind, Target target, boolean match, ItemStack item, ItemStack intended, List<Target> set) {
            this(kind, target, match, item, intended, set, null);
        }
    }

    /**
     * SA4.1: a single click as the player made it: the operation and amount it chose, and what the clicked slot and
     * the cursor held then (item, count and components). Planned again after a {@code BUSY} only while both are
     * exactly the same; it never becomes another operation. {@code held} (SA5): a swap's hotbar or offhand stack.
     */
    private record Click(ShulkerOp op, int inner, int other, ShulkerAmount amount, ItemStack there, ItemStack cursor,
            ItemStack held) {
    }

    /** The player's end of a swap as shown now; empty for every other operation. */
    private static ItemStack held(ShulkerOp op, int button) {
        var player = Minecraft.getInstance().player;
        return op == ShulkerOp.SWAP_PLAYER && player != null ? player.getInventory().getItem(button) : ItemStack.EMPTY;
    }

    /** Why a gesture stopped: CLOSED says nothing (the screen is gone), the others say why on the action bar. */
    private enum Stop { CLOSED, REFUSED, INTERRUPTED }

    private static Mode mode = Mode.NONE;
    private static int button = -1;
    private static AbstractContainerScreen<?> screen;
    private static AbstractContainerMenu menu;
    private static int boxSlot = -1;
    private static ItemStack source = ItemStack.EMPTY;
    private static Target pressed;
    private static Target last;
    private static final Set<Target> MOVED = new HashSet<>();
    /** SA3.5: the destinations of a left drag with a cursor stack, in vanilla's quick-craft order. */
    private static final java.util.LinkedHashSet<Target> SPREAD_SET = new java.util.LinkedHashSet<>();
    private static final ArrayDeque<Step> QUEUE = new ArrayDeque<>();
    /** {@link ShulkerAccessClient#completions()} when this engine's request was sent; -1 when none is in flight. */
    private static long awaiting = -1;
    /** Whether this gesture asked for a fresh observation that has not completed yet. */
    private static boolean observing;
    private static int observations;
    /** {@link ShulkerAccessClient#externalChanges()} when the gesture started. */
    private static long external;
    private static final WheelAccumulator WHEEL = new WheelAccumulator();
    private static AbstractContainerScreen<?> wheelScreen;
    /** The previous left press on a shown box's screen, for vanilla's double-click. */
    private static AbstractContainerScreen<?> clickScreen;
    private static Target clickTarget;
    private static long clickAt;
    private static int clickButton = -1;
    private static ItemStack clickItem = ItemStack.EMPTY;
    private static long sent;
    private static long skipped;
    private static long stops;
    private static long observed;
    /** SA4.1: the step whose request is in flight, kept to plan it again after a {@code BUSY}. */
    private static Step inFlight;
    /** SA4.1: when the step waiting after a {@code BUSY} may be planned again (System.nanoTime), or -1. */
    private static long retryAt = -1;
    /** SA4.1: the selected tab's box slot when the backoff began; a change stops the recovery. */
    private static int retryTab = -1;
    private static int stepBusy;
    private static int recoveries;
    /** Development only: counts of recoveries, exhausted recoveries and recoveries stopped by a change. */
    private static long recovered;
    private static long exhausted;
    private static long recoveryStops;
    /** Development only: while on, a step waiting after a {@code BUSY} waits (tests change things meanwhile). */
    private static boolean holdRecovery;
    /** SA4.1: the running click was made in the floating panel; closing the panel stops it. */
    private static boolean panelClick;

    private ViewGestures() {
    }

    // ---- Events from ShulkerAccessHooks (a writable view is shown on the screen) ----

    /** A press on a shown box's screen; true when a gesture took it. */
    static boolean press(AbstractContainerScreen<?> on, int box, double x, double y, int pressedButton,
            boolean shift) {
        InventoryGestureSettings settings = InventoryGestureSettings.current();
        if (mode != Mode.NONE && mode != Mode.STOPPED) {
            return false;
        }
        Target target = target(on, x, y);
        if (target == null) {
            return false;
        }
        AbstractContainerMenu current = on.getMenu();
        ItemStack carried = current.getCarried();
        Mode next = null;
        if (settings != null && pressedButton == RIGHT && settings.rmbDrag() && !carried.isEmpty()
                && accepts(on, box, target, carried)) {
            next = Mode.RIGHT_DRAG;
        } else if (settings != null && pressedButton == LEFT && settings.lmbCollect() && !carried.isEmpty()
                && ItemStack.isSameItemSameComponents(item(on, box, target), carried)) {
            next = shift ? Mode.SHIFT_COLLECT_PENDING : Mode.COLLECT_PENDING;
        } else if (settings != null && pressedButton == LEFT && settings.shiftDrag() && shift && carried.isEmpty()) {
            // Like Mouse Tweaks' own Shift-drag, it may start over an empty slot.
            next = Mode.SHIFT_DRAG;
        } else if (pressedButton == LEFT && !shift && !carried.isEmpty()
                && (target.box() || ShulkerAccessClient.spreads())) {
            // Vanilla places a left-pressed stack on release, and a drag over several slots splits it evenly. With the
            // negotiated even split (SA3.5) a drag that starts on a player slot is this engine's too, so one that
            // crosses the box is one atomic operation; without it, a player-slot press stays vanilla's.
            next = Mode.PLACE_PENDING;
        }
        if (next == null) {
            return false;
        }
        if (running() || ShulkerAccessClient.busy()) {
            return true; // the previous gesture is still being carried out: this press is consumed, not queued
        }
        begin(on, box);
        mode = next;
        button = pressedButton;
        pressed = target;
        last = target;
        SPREAD_SET.clear();
        switch (next) {
            case PLACE_PENDING -> spreadVisit(target);
            case RIGHT_DRAG -> enqueue(Kind.PLACE_ONE, target);
            case SHIFT_DRAG -> {
                MOVED.add(target);
                if (!item(on, box, target).isEmpty()) enqueue(Kind.QUICK_MOVE, target);
            }
            default -> {
            }
        }
        pump();
        return true;
    }

    /** A drag of the gesture's button; true when consumed (always, while a gesture runs). */
    static boolean drag(AbstractContainerScreen<?> on, double x, double y, int dragged) {
        if (mode == Mode.NONE || dragged != button || on != screen) {
            return false;
        }
        if (mode == Mode.STOPPED || mode == Mode.SPLIT_REFUSED) {
            return true;
        }
        Target target = target(on, x, y);
        if (sameTarget(target, last)) {
            return true;
        }
        if (mode == Mode.PLACE_PENDING || mode == Mode.SPREAD) {
            last = target;
            if (target == null || mode == Mode.PLACE_PENDING && sameTarget(target, pressed)) {
                return true; // leaving the pressed target and coming back is still a plain click
            }
            if (!ShulkerAccessClient.spreads()) {
                // Without the negotiated even split (an older server): nothing is placed, the cursor keeps its stack,
                // and the view says why (SA3.4).
                mode = Mode.SPLIT_REFUSED;
                ContainerViews.refused(on);
                return true;
            }
            mode = Mode.SPREAD;
            spreadVisit(target);
            return true;
        }
        if (mode == Mode.COLLECT_PENDING) {
            mode = Mode.COLLECT;
            enqueue(Kind.COLLECT, pressed); // the press is the first visit
        } else if (mode == Mode.SHIFT_COLLECT_PENDING) {
            mode = Mode.SHIFT_COLLECT;
            MOVED.add(pressed);
            enqueue(Kind.QUICK_MOVE, pressed);
        }
        last = target; // leaving to empty space and coming back is a new visit, as in Mouse Tweaks (Q-MT2)
        if (target != null) {
            switch (mode) {
                case RIGHT_DRAG -> enqueue(Kind.PLACE_ONE, target);
                case COLLECT -> enqueue(Kind.COLLECT, target);
                case SHIFT_COLLECT, SHIFT_DRAG -> {
                    if (MOVED.add(target)) enqueue(Kind.QUICK_MOVE, target);
                }
                default -> {
                }
            }
        }
        pump();
        return true;
    }

    /** The gesture's release; true when consumed. The queued steps are still carried out after it. */
    static boolean release(AbstractContainerScreen<?> on, int released) {
        if (mode == Mode.NONE || released != button || on != screen) {
            return false;
        }
        if (mode == Mode.COLLECT_PENDING || mode == Mode.PLACE_PENDING) {
            enqueue(Kind.PLAIN_LEFT, pressed);
        } else if (mode == Mode.SPREAD) {
            spreadRelease();
        } else if (mode == Mode.SHIFT_COLLECT_PENDING) {
            enqueue(Kind.QUICK_MOVE, pressed);
        }
        mode = Mode.NONE;
        button = -1;
        pump();
        return true;
    }

    /**
     * Every press on a shown box's screen, before anything else sees it (even while a request is in flight): records
     * it for vanilla's double-click and returns true when it is the second press of one, which this engine then owns.
     * A double-click is the same button, on the same target of the same screen, within 250 ms. Without Shift it
     * collects the cursor's item from the box and the player's inventory in vanilla's order once the first press's
     * pickup has completed; with Shift after a Shift press it moves every stack of the first press's item on the same
     * side, like vanilla's Shift + double-click.
     */
    static boolean doublePress(AbstractContainerScreen<?> on, int box, double x, double y, int pressedButton,
            boolean shift) {
        long now = System.nanoTime();
        Target target = target(on, x, y);
        boolean twice = pressedButton == LEFT && target != null && on == clickScreen && clickButton == pressedButton
                && sameTarget(target, clickTarget) && now - clickAt < DOUBLE_CLICK_NANOS;
        ItemStack firstItem = clickItem;
        clickScreen = on;
        clickTarget = target;
        clickAt = now;
        clickButton = pressedButton;
        clickItem = target == null ? ItemStack.EMPTY : item(on, box, target).copy();
        if (!twice || mode != Mode.NONE && mode != Mode.STOPPED) {
            return false;
        }
        clickTarget = null; // a third press starts over, as vanilla's own pair does
        if (shift && firstItem.isEmpty()) {
            return false;
        }
        if (!running() || screen != on || boxSlot != box) {
            begin(on, box);
        }
        QUEUE.add(new Step(shift ? Kind.SHIFT_DOUBLE : Kind.DOUBLE_COLLECT, target, false,
                shift ? firstItem : null, null));
        pump();
        return true;
    }

    /**
     * The wheel over a shown box's screen; true when consumed. Over a box cell or a player storage slot holding
     * something, with an empty cursor and Mouse Tweaks' wheel transfer on: one PUSH_ONE or PULL_ONE intent per whole
     * wheel step (at most 8 per event, like Mouse Tweaks), appended to a running gesture of the same box.
     */
    static boolean scroll(AbstractContainerScreen<?> on, int box, double x, double y, double vertical) {
        InventoryGestureSettings settings = InventoryGestureSettings.current();
        Target target = target(on, x, y);
        if (settings == null || !settings.wheelTransfer() || target == null) {
            return false;
        }
        if (!ShulkerAccessClient.singleTransfers()) {
            ContainerViews.refused(on); // an older server: the transfer cannot be expressed safely (SA3.4)
            return true;
        }
        if (wheelScreen != on) {
            wheelScreen = on;
            WHEEL.reset();
        }
        if (mode != Mode.NONE && mode != Mode.STOPPED || !on.getMenu().getCarried().isEmpty()
                || item(on, box, target).isEmpty() || running() && (screen != on || boxSlot != box)) {
            return true; // Mouse Tweaks' rule: an empty cursor over a stack; a drag in progress keeps the wheel
        }
        int steps = WHEEL.add(settings.pushAmount(vertical));
        if (steps == 0) {
            return true;
        }
        if (!running()) {
            begin(on, box);
        }
        for (int i = 0; i < Math.abs(steps); i++) {
            enqueue(steps > 0 ? Kind.PUSH_ONE : Kind.PULL_ONE, target);
        }
        pump();
        return true;
    }

    /**
     * SA4.1 single click [PO brief SA4.1 final qualification, 2026-12-20]: a click on a box cell (panel or tab), or a
     * Shift + click that moves a player stack into the box, whose action the client can send now under a held
     * revision. It runs as a one-step gesture, so an explicit {@code BUSY} answer is recovered through the same bounded
     * contract as a gesture step ({@link #MAX_STEP_BUSY}, backoff, stops); every other answer ends it as before, without
     * a new notice. A click that needs an observation first is not taken (false): an observation cannot authorize the
     * click that asked for it, so the caller keeps the existing path, where the player clicks again.
     *
     * @param slot the player slot of a Shift + click into the box, or null for a box cell {@code inner}
     */
    static boolean click(AbstractContainerScreen<?> on, int box, ShulkerOp op, int inner, Slot slot, ShulkerAmount amount,
            boolean panel) {
        if (!canStart(box)) {
            return false;
        }
        return start(on, box, op, inner, slot == null ? 0 : slot.index,
                slot == null ? new Target(inner, null) : new Target(-1, slot), amount, panel);
    }

    /**
     * SA5: Alt + right-click on a box in the parent's own grid: the cursor's stack into the first cells that take it.
     * The whole box is what the player saw, so any change to it stops a recovery. Same contract as {@link #click}.
     */
    static boolean insertAuto(AbstractContainerScreen<?> on, int box) {
        return canStart(box) && start(on, box, ShulkerOp.INSERT, ShulkerAccessLimits.AUTO_SLOT, 0,
                new Target(-1, on.getMenu().getSlot(box)), ShulkerAmount.ALL, false);
    }

    /** SA5: the number or offhand key over a cell ({@code button}: vanilla's). Same contract as {@link #click}. */
    static boolean swap(AbstractContainerScreen<?> on, int box, int cell, int button, boolean panel) {
        return canStart(box) && start(on, box, ShulkerOp.SWAP_PLAYER, cell, button, new Target(cell, null),
                ShulkerAmount.ALL, panel);
    }

    private static boolean canStart(int box) {
        return (mode == Mode.NONE || mode == Mode.STOPPED) && !running() && ShulkerAccessClient.canActNow(box);
    }

    private static boolean start(AbstractContainerScreen<?> on, int box, ShulkerOp op, int inner, int other,
            Target target, ShulkerAmount amount, boolean panel) {
        begin(on, box);
        panelClick = panel;
        Click click = new Click(op, inner, other, amount, item(on, box, target).copy(), menu.getCarried().copy(),
                held(op, other).copy());
        QUEUE.add(new Step(Kind.CLICK, target, false, null, null, null, click));
        pump();
        return true;
    }

    /**
     * A single click, planned again: exactly the same clicked slot and cursor, and the revision it was made under
     * still held (never a fresh observation); otherwise it stops and nothing is sent.
     */
    private static Run click(Step step) {
        Click c = step.click();
        if (!ItemStack.matches(item(screen, boxSlot, step.target()), c.there())
                || !ItemStack.matches(menu.getCarried(), c.cursor())
                || !ItemStack.matches(held(c.op(), c.other()), c.held())) {
            stop(Stop.INTERRUPTED, "what the click meant to move changed");
            return Run.STOPPED;
        }
        if (!ShulkerAccessClient.canActNow(boxSlot)) {
            stop(Stop.INTERRUPTED, "the revision the click was made under is gone");
            return Run.STOPPED;
        }
        return send(ShulkerAccessClient.observe(boxSlot, c.op(), c.inner(), c.other(), c.amount()));
    }

    // ---- SA3.5 even split ----

    /**
     * A target the drag reaches, added as vanilla's quick craft adds a slot: while the cursor holds more items than
     * the set has slots, and only a slot that can take the cursor's stack (empty, or the same item and components
     * within its limit, a slot that accepts it; for the box, an item a box may hold).
     */
    private static void spreadVisit(Target t) {
        ItemStack carried = menu.getCarried();
        if (carried.isEmpty() || SPREAD_SET.contains(t) || carried.getCount() <= SPREAD_SET.size()
                || !spreadable(t, carried)) {
            return;
        }
        SPREAD_SET.add(t);
    }

    private static boolean spreadable(Target t, ItemStack carried) {
        if (t.box()) {
            ItemStack there = cells().get(t.cell());
            return carried.getItem().canFitInsideContainerItems() && (there.isEmpty()
                    || ItemStack.isSameItemSameComponents(there, carried) && there.getCount() <= Math.min(
                            carried.getMaxStackSize(), unified.protocol.shulker.ShulkerPlanner.CONTAINER_LIMIT));
        }
        Slot slot = t.slot();
        ItemStack in = slot.getItem();
        return slot.isActive() && slot.mayPlace(carried) && (in.isEmpty() || ItemStack.isSameItemSameComponents(in, carried)
                && in.getCount() <= Math.min(carried.getMaxStackSize(), slot.getMaxStackSize(carried)));
    }

    /**
     * The release of an even split. One destination is vanilla's plain left click there; player slots only are
     * vanilla's own quick craft on visible slots; anything with a box cell is one SA_SPREAD.
     */
    private static void spreadRelease() {
        List<Target> set = new ArrayList<>(SPREAD_SET);
        SPREAD_SET.clear();
        if (set.isEmpty()) {
            return;
        }
        if (set.size() == 1) {
            enqueue(Kind.PLAIN_LEFT, set.getFirst());
            return;
        }
        boolean cells = set.stream().anyMatch(Target::box);
        if (QUEUE.size() >= MAX_QUEUE) {
            skipped++;
            return;
        }
        QUEUE.add(new Step(cells ? Kind.SPREAD : Kind.SPREAD_VANILLA, set.getFirst(), false, null,
                menu.getCarried().copy(), List.copyOf(set)));
    }

    /** Sends a spread, planned again now: every destination must still qualify, or the gesture stops. */
    private static Run spread(Step step) {
        ItemStack carried = menu.getCarried();
        List<Target> set = step.set();
        if (carried.getCount() < set.size()) {
            stop(Stop.INTERRUPTED, "the cursor no longer holds enough for every destination");
            return Run.STOPPED;
        }
        int mask = 0;
        List<Integer> players = new ArrayList<>();
        for (Target t : set) {
            if (!spreadable(t, carried)) {
                stop(Stop.INTERRUPTED, "a destination of the split no longer qualifies");
                return Run.STOPPED;
            }
            if (t.box()) mask |= 1 << t.cell();
            else players.add(t.slot().index);
        }
        if (step.kind() == Kind.SPREAD_VANILLA) {
            return vanillaSpread(set) ? Run.SENT : Run.STOPPED;
        }
        players.sort(null);
        ShulkerAccessClient.Intent intent = ShulkerAccessClient.observeSpread(boxSlot, mask, players);
        if (intent == null) {
            stop(Stop.REFUSED, "the even split is not available");
            return Run.STOPPED;
        }
        return send(intent);
    }

    /** Vanilla's quick craft (type 0, left button) over visible player slots only: start, each slot, end. */
    private static boolean vanillaSpread(List<Target> set) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameMode == null || mc.player == null) {
            stop(Stop.INTERRUPTED, "no game mode");
            return false;
        }
        for (Target t : set) {
            if (t.box() || t.slot().container != mc.player.getInventory()) {
                stop(Stop.INTERRUPTED, "a vanilla split may only reach the player's slots");
                return false;
            }
        }
        int id = menu.containerId;
        mc.gameMode.handleContainerInput(id, AbstractContainerMenu.SLOT_CLICKED_OUTSIDE,
                AbstractContainerMenu.getQuickcraftMask(0, 0), ContainerInput.QUICK_CRAFT, mc.player);
        for (Target t : set) {
            mc.gameMode.handleContainerInput(id, t.slot().index, AbstractContainerMenu.getQuickcraftMask(1, 0),
                    ContainerInput.QUICK_CRAFT, mc.player);
        }
        mc.gameMode.handleContainerInput(id, AbstractContainerMenu.SLOT_CLICKED_OUTSIDE,
                AbstractContainerMenu.getQuickcraftMask(2, 0), ContainerInput.QUICK_CRAFT, mc.player);
        ShulkerAccessClient.forgetTokens();
        sent++;
        return true;
    }

    /** The screen closed or re-initialized, or focus was lost: nothing more is sent. */
    static void cancel() {
        if (!QUEUE.isEmpty()) {
            skipped += QUEUE.size();
        }
        QUEUE.clear();
        mode = Mode.NONE;
        button = -1;
        awaiting = -1;
        observing = false;
        clearRecovery();
        MOVED.clear();
        SPREAD_SET.clear();
        WHEEL.reset();
        clickTarget = null;
    }

    /** Whether a gesture still has steps to carry out (its input waits like any Shulker Access request). */
    static boolean running() {
        return !QUEUE.isEmpty() || awaiting >= 0 || observing;
    }

    /** Whether a step is waiting for its retry after a {@code BUSY} (SA4.1). */
    static boolean recovering() {
        return retryAt >= 0;
    }

    private static void clearRecovery() {
        inFlight = null;
        retryAt = -1;
        retryTab = -1;
        stepBusy = 0;
        recoveries = 0;
    }

    /**
     * SA4.1: after a {@code BUSY} answer, waits and plans {@code step} again (null: the step is still first in the queue,
     * as after a fresh observation's {@code BUSY}). False when the recovery budget is spent: the caller stops.
     */
    private static boolean recover(Step step) {
        if (stepBusy >= MAX_STEP_BUSY || recoveries >= MAX_RECOVERIES) {
            exhausted++;
            return false;
        }
        if (step != null) QUEUE.addFirst(step);
        retryAt = System.nanoTime() + BACKOFF_NANOS[stepBusy];
        retryTab = selectedTab();
        stepBusy++;
        recoveries++;
        recovered++;
        return true;
    }

    /** The box slot of the tab Inventory Tabs shows on the gesture's screen, or -1. */
    private static int selectedTab() {
        var view = screen == null ? null : ContainerViews.active(screen);
        return view == null ? -1 : view.boxSlot();
    }

    private static boolean answeredBusy() {
        return ShulkerAccessClient.lastStatusForDevelopment() == unified.protocol.shulker.ShulkerStatus.BUSY;
    }

    // ---- Carrying out ----

    /** Sends the next step when nothing is in flight; called on every event and every client tick. */
    static void pump() {
        while (running()) {
            if (!ready()) {
                stop(closed() ? Stop.CLOSED : Stop.INTERRUPTED, "the menu, the box or access changed");
                return;
            }
            if (ShulkerAccessClient.externalChanges() != external) {
                stop(Stop.INTERRUPTED, "a change this gesture did not make");
                return;
            }
            if (ShulkerAccessClient.busy()) {
                return;
            }
            if (awaiting >= 0) {
                awaiting = -1;
                Step answered = inFlight;
                inFlight = null;
                if (ShulkerAccessClient.lastForDevelopment() != ShulkerAccessClient.Last.OK) {
                    if (answered != null && answeredBusy()) {
                        if (!recover(answered)) {
                            stop(Stop.REFUSED, "the server stayed busy; the recovery budget is spent");
                        }
                        return;
                    }
                    String why = "the server refused a step: " + ShulkerAccessClient.lastStatusForDevelopment() + "/"
                            + ShulkerAccessClient.lastDetailForDevelopment();
                    // A single click's refusal says what it said before SA4.1, nothing more.
                    stop(answered != null && answered.kind() == Kind.CLICK ? Stop.CLOSED : Stop.REFUSED, why);
                    return;
                }
                stepBusy = 0;
            }
            if (observing) {
                observing = false;
                if (!ShulkerAccessClient.hasToken(boxSlot)) {
                    if (answeredBusy()) {
                        if (!recover(null)) {
                            stop(Stop.REFUSED, "the server stayed busy; the recovery budget is spent");
                        }
                        return;
                    }
                    stop(Stop.REFUSED, "the server refused a fresh observation");
                    return;
                }
            }
            if (retryAt >= 0) {
                if (holdRecovery || System.nanoTime() < retryAt) {
                    return;
                }
                if (selectedTab() != retryTab) {
                    stop(Stop.INTERRUPTED, "the selected tab changed while the server was busy");
                    return;
                }
                retryAt = -1;
            }
            Step step = QUEUE.peek();
            if (step == null) {
                return;
            }
            switch (run(step)) {
                case SENT -> {
                    Step done = QUEUE.poll();
                    if (awaiting >= 0) inFlight = done; // a Shulker Access request, not a vanilla click
                }
                case SKIPPED -> {
                    QUEUE.poll();
                    skipped++;
                }
                case OBSERVE -> {
                    if (observations >= MAX_OBSERVATIONS || !observe()) {
                        stop(Stop.INTERRUPTED, "no fresh observation could be asked for");
                    }
                    return; // the step stays first and is planned again under the new observation
                }
                case EXPANDED -> {
                }
                case STOPPED -> {
                    return;
                }
            }
        }
    }

    /** A step's outcome; EXPANDED replaced it with its expansion, which the next loop of {@link #pump} runs. */
    private enum Run { SENT, SKIPPED, EXPANDED, OBSERVE, STOPPED }

    /** Asks the server for a fresh observation of the gesture's box; false when none could be sent. */
    private static boolean observe() {
        ShulkerAccessClient.forgetTokens();
        ShulkerAccessClient.prefetch(boxSlot);
        if (!ShulkerAccessClient.busy()) {
            return false;
        }
        observing = true;
        observations++;
        observed++;
        return true;
    }

    /** Runs the first step: sent, skipped (it no longer applies), or waiting for a fresh observation. */
    private static Run run(Step step) {
        Target t = step.target();
        ItemStack carried = menu.getCarried();
        switch (step.kind()) {
            case DOUBLE_COLLECT -> {
                QUEUE.poll();
                expandDouble(carried, t);
                return Run.EXPANDED;
            }
            case SHIFT_DOUBLE -> {
                QUEUE.poll();
                expandShiftDouble(step.item(), t);
                return Run.EXPANDED;
            }
            case CLICK -> {
                return click(step);
            }
            default -> {
            }
        }
        Run kept = intended(step, carried);
        if (kept != null) {
            return kept;
        }
        if (step.kind() == Kind.SPREAD || step.kind() == Kind.SPREAD_VANILLA) {
            if (step.kind() == Kind.SPREAD && (!ShulkerAccessClient.hasToken(boxSlot)
                    || !ShulkerAccessClient.atOwnState())) {
                return Run.OBSERVE;
            }
            return spread(step);
        }
        boolean wheel = step.kind() == Kind.PUSH_ONE || step.kind() == Kind.PULL_ONE;
        if (!wheel && !t.box() && step.kind() != Kind.QUICK_MOVE) {
            return vanilla(step.kind(), t.slot(), carried) ? Run.SENT : Run.SKIPPED;
        }
        ShulkerAccessClient.Intent intent = wheel ? wheelIntent(step) : intent(step, carried);
        if (intent == null) {
            return Run.SKIPPED;
        }
        // Built only under a revision of the state the client shows now (SA3.4, Q-SA33-2).
        if (!ShulkerAccessClient.hasToken(boxSlot) || !ShulkerAccessClient.atOwnState()) {
            return Run.OBSERVE;
        }
        return send(intent);
    }

    /**
     * Q-SA34-1 [Approved with constraints 2026-12-18, PO]: a step rebuilt after a fresh observation keeps the item it
     * was meant to move. A step whose intended stack is gone is skipped (nothing to do); one that would now move a
     * different item or components stops the gesture, since its intent can no longer be established. Null to go on.
     */
    private static Run intended(Step step, ItemStack carried) {
        ItemStack want = step.intended();
        if (want == null) {
            return null;
        }
        ItemStack now = switch (step.kind()) {
            case PLACE_ONE, PLAIN_LEFT, COLLECT, SPREAD, SPREAD_VANILLA -> carried;
            case QUICK_MOVE, PUSH_ONE, PULL_ONE -> item(screen, boxSlot, step.target());
            default -> null;
        };
        if (now == null) {
            return null;
        }
        if (want.isEmpty() || now.isEmpty()) {
            // Nothing was meant to move (an empty slot a drag crossed), or it is gone: nothing to do.
            return step.kind() == Kind.PLAIN_LEFT && want.isEmpty() ? null : Run.SKIPPED;
        }
        if (!ItemStack.isSameItemSameComponents(want, now)) {
            stop(Stop.INTERRUPTED, "a later step would move a different item");
            return Run.STOPPED;
        }
        return null;
    }

    /** Sends one built request and waits for its answer. */
    private static Run send(ShulkerAccessClient.Intent intent) {
        long before = ShulkerAccessClient.completions();
        if (!ShulkerAccessClient.act(intent)) {
            stop(Stop.INTERRUPTED, "a step could not be sent");
            return Run.STOPPED;
        }
        awaiting = before;
        sent++;
        return Run.SENT;
    }

    /** The Shulker Access operation for a step, planned from what the player's client shows now; null to skip. */
    private static ShulkerAccessClient.Intent intent(Step step, ItemStack carried) {
        Kind kind = step.kind();
        Target t = step.target();
        if (!t.box()) {
            Slot slot = t.slot();
            boolean matches = (!step.match() || ItemStack.isSameItemSameComponents(slot.getItem(), carried))
                    && (step.item() == null || ItemStack.isSameItemSameComponents(slot.getItem(), step.item()));
            if (!slot.hasItem() || !slot.getItem().getItem().canFitInsideContainerItems() || !matches) {
                return null;
            }
            return ShulkerAccessClient.observe(boxSlot, ShulkerOp.QUICK_MOVE_IN, ShulkerAccessLimits.AUTO_SLOT,
                    slot.index, ShulkerAmount.ALL);
        }
        ItemStack there = cells().get(t.cell());
        return switch (kind) {
            case PLACE_ONE -> !carried.isEmpty() && fitsOne(there, carried)
                    ? ShulkerAccessClient.observe(boxSlot, ShulkerOp.INSERT, t.cell(), 0, ShulkerAmount.ONE) : null;
            case COLLECT -> !carried.isEmpty() && !there.isEmpty() && ItemStack.isSameItemSameComponents(there, carried)
                    && carried.getCount() < carried.getMaxStackSize()
                    ? ShulkerAccessClient.observe(boxSlot, ShulkerOp.EXTRACT, t.cell(), 0, ShulkerAmount.ALL) : null;
            case QUICK_MOVE -> !there.isEmpty() && (!step.match() || ItemStack.isSameItemSameComponents(there, carried))
                    && (step.item() == null || ItemStack.isSameItemSameComponents(there, step.item()))
                    ? ShulkerAccessClient.observe(boxSlot, ShulkerOp.QUICK_MOVE_OUT, t.cell(), 0, ShulkerAmount.ALL)
                    : null;
            case PLAIN_LEFT -> carried.isEmpty() ? null
                    : there.isEmpty() || ItemStack.isSameItemSameComponents(there, carried)
                            ? ShulkerAccessClient.observe(boxSlot, ShulkerOp.INSERT, t.cell(), 0, ShulkerAmount.ALL)
                            : ShulkerAccessClient.observe(boxSlot, ShulkerOp.SWAP, t.cell(), 0, ShulkerAmount.ALL);
            default -> null;
        };
    }

    /**
     * A wheel step as a single-item transfer (Q-SA33-1), with Mouse Tweaks' rules (mouse-tweaks-v1.md §4.4): push
     * moves one item of the hovered stack to the first stack of the same item with room on the other side, else its
     * first empty slot that takes it; pull moves one item of the hovered stack's kind from the first such stack on the
     * other side into the hovered stack, if it has room. The other side's order is the menu order (cells 0–26, then
     * the player's slots in the parent menu's order), reversed for "last to first". The server checks both ends.
     */
    private static ShulkerAccessClient.Intent wheelIntent(Step step) {
        InventoryGestureSettings settings = InventoryGestureSettings.current();
        if (settings == null || !menu.getCarried().isEmpty()) {
            return null;
        }
        boolean reverse = settings.lastToFirst();
        boolean push = step.kind() == Kind.PUSH_ONE;
        Target t = step.target();
        List<ItemStack> cells = cells();
        if (t.box()) {
            ItemStack there = cells.get(t.cell());
            if (there.isEmpty()) {
                return null;
            }
            if (push) {
                Slot to = playerTarget(there, reverse);
                return to == null ? null : ShulkerAccessClient.observe(boxSlot, ShulkerOp.QUICK_MOVE_OUT, t.cell(),
                        to.index, ShulkerAmount.ONE);
            }
            if (!fitsOne(there, there)) {
                return null;
            }
            Slot from = playerSource(there, reverse);
            return from == null ? null : ShulkerAccessClient.observe(boxSlot, ShulkerOp.QUICK_MOVE_IN, t.cell(),
                    from.index, ShulkerAmount.ONE);
        }
        Slot slot = t.slot();
        ItemStack held = slot.getItem();
        if (held.isEmpty() || !slot.isActive() || !slot.allowModification(Minecraft.getInstance().player)) {
            return null;
        }
        if (push) {
            if (!held.getItem().canFitInsideContainerItems()) {
                return null;
            }
            int cell = cellTarget(cells, held, reverse);
            return cell < 0 ? null : ShulkerAccessClient.observe(boxSlot, ShulkerOp.QUICK_MOVE_IN, cell, slot.index,
                    ShulkerAmount.ONE);
        }
        if (!acceptsOne(slot, held)) {
            return null;
        }
        int cell = cellSource(cells, held, reverse);
        return cell < 0 ? null : ShulkerAccessClient.observe(boxSlot, ShulkerOp.QUICK_MOVE_OUT, cell, slot.index,
                ShulkerAmount.ONE);
    }

    /** The player's 36 storage slots of the parent menu, in menu order (reversed for "last to first"). */
    private static List<Slot> playerSlots(boolean reverse) {
        List<Slot> out = new ArrayList<>();
        for (Slot s : menu.slots) {
            if (s.index != boxSlot && s.container instanceof Inventory && s.getContainerSlot() >= 0
                    && s.getContainerSlot() < Inventory.INVENTORY_SIZE && s.isActive()) {
                out.add(s);
            }
        }
        return reverse ? out.reversed() : out;
    }

    private static Slot playerTarget(ItemStack item, boolean reverse) {
        Slot empty = null;
        for (Slot s : playerSlots(reverse)) {
            if (!acceptsOne(s, item)) continue;
            if (s.hasItem()) return s; // a stack of the same item with room comes first
            if (empty == null) empty = s;
        }
        return empty;
    }

    private static Slot playerSource(ItemStack item, boolean reverse) {
        for (Slot s : playerSlots(reverse)) {
            if (s.hasItem() && ItemStack.isSameItemSameComponents(s.getItem(), item) && s.mayPickup(Minecraft.getInstance().player)) {
                return s;
            }
        }
        return null;
    }

    private static int cellTarget(List<ItemStack> cells, ItemStack item, boolean reverse) {
        int empty = -1;
        for (int n = 0; n < cells.size(); n++) {
            int i = reverse ? cells.size() - 1 - n : n;
            ItemStack there = cells.get(i);
            if (!fitsOne(there, item)) continue;
            if (!there.isEmpty()) return i;
            if (empty < 0) empty = i;
        }
        return empty;
    }

    private static int cellSource(List<ItemStack> cells, ItemStack item, boolean reverse) {
        for (int n = 0; n < cells.size(); n++) {
            int i = reverse ? cells.size() - 1 - n : n;
            if (!cells.get(i).isEmpty() && ItemStack.isSameItemSameComponents(cells.get(i), item)) return i;
        }
        return -1;
    }

    /**
     * Vanilla's PICKUP_ALL, expanded when it runs (the first press's pickup has completed): only with a cursor stack
     * and an empty double-clicked target; COLLECT steps for every stack of the cursor's item, the box's cells first,
     * then the player's slots (the order of a placed box's menu), stacks below their maximum in a first pass and full
     * ones in a second. Each step is planned again when it is sent.
     */
    private static void expandDouble(ItemStack carried, Target t) {
        if (carried.isEmpty() || !item(screen, boxSlot, t).isEmpty()) {
            skipped++;
            return;
        }
        List<Step> steps = new ArrayList<>();
        List<ItemStack> cells = cells();
        List<Slot> players = playerSlots(false);
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < cells.size(); i++) {
                ItemStack s = cells.get(i);
                if (pickAll(s, carried, pass)) {
                    steps.add(new Step(Kind.COLLECT, new Target(i, null), false, null, carried.copy()));
                }
            }
            for (Slot s : players) {
                if (pickAll(s.getItem(), carried, pass)) {
                    steps.add(new Step(Kind.COLLECT, new Target(-1, s), false, null, carried.copy()));
                }
            }
        }
        addFirst(steps);
    }

    private static boolean pickAll(ItemStack s, ItemStack carried, int pass) {
        return !s.isEmpty() && ItemStack.isSameItemSameComponents(s, carried)
                && (pass == 1) == (s.getCount() == s.getMaxStackSize());
    }

    /**
     * Vanilla's Shift + double-click, expanded when it runs: a QUICK_MOVE step for every stack of {@code item} on the
     * double-clicked side (the box's cells, or the player's slots).
     */
    private static void expandShiftDouble(ItemStack item, Target t) {
        List<Step> steps = new ArrayList<>();
        if (t.box()) {
            List<ItemStack> cells = cells();
            for (int i = 0; i < cells.size(); i++) {
                if (ItemStack.isSameItemSameComponents(cells.get(i), item)) {
                    steps.add(new Step(Kind.QUICK_MOVE, new Target(i, null), false, item, item.copy()));
                }
            }
        } else {
            for (Slot s : playerSlots(false)) {
                if (ItemStack.isSameItemSameComponents(s.getItem(), item)) {
                    steps.add(new Step(Kind.QUICK_MOVE, new Target(-1, s), false, item, item.copy()));
                }
            }
        }
        addFirst(steps);
    }

    /** Puts {@code steps} first, in order, within the queue's bound; the excess is skipped. */
    private static void addFirst(List<Step> steps) {
        int room = MAX_QUEUE - QUEUE.size();
        if (steps.size() > room) {
            skipped += steps.size() - room;
            steps = steps.subList(0, Math.max(0, room));
        }
        for (int i = steps.size() - 1; i >= 0; i--) {
            QUEUE.addFirst(steps.get(i));
        }
    }

    /**
     * A vanilla click on a player slot, checked on the client's predicted state like Mouse Tweaks' own clicks. It
     * changes what the server observed, so the revision held now is dropped; the next box step asks for a fresh
     * observation first (SA3.4).
     */
    private static boolean vanilla(Kind kind, Slot slot, ItemStack carried) {
        Minecraft mc = Minecraft.getInstance();
        boolean ok;
        switch (kind) {
            case PLACE_ONE -> {
                if (carried.isEmpty() || !acceptsOne(slot, carried)) return false;
                ok = click(mc, slot, 1);
            }
            case COLLECT -> {
                ItemStack in = slot.getItem();
                int sum = carried.getCount() + in.getCount();
                if (carried.isEmpty() || !ItemStack.isSameItemSameComponents(in, carried) || sum > carried.getMaxStackSize()
                        || !slot.mayPickup(mc.player)) return false;
                ok = click(mc, slot, 0) && menu.getCarried().isEmpty() && click(mc, slot, 0);
            }
            case PLAIN_LEFT -> ok = click(mc, slot, 0);
            default -> {
                return false;
            }
        }
        ShulkerAccessClient.forgetTokens();
        if (!ok) {
            stop(Stop.INTERRUPTED, "a vanilla click did not go as predicted");
        }
        sent++;
        return true;
    }

    private static boolean click(Minecraft mc, Slot slot, int clickButton) {
        if (mc.gameMode == null || mc.player == null || slot.container != mc.player.getInventory()) {
            return false;
        }
        mc.gameMode.handleContainerInput(menu.containerId, slot.index, clickButton, ContainerInput.PICKUP, mc.player);
        return true;
    }

    private static void stop(Stop why, String detail) {
        boolean pendingWork = !QUEUE.isEmpty() || observing || mode != Mode.NONE && mode != Mode.STOPPED;
        if (pendingWork || why == Stop.REFUSED) {
            LOGGER.debug("[shulker_access] a gesture over a shown box stopped: {}", detail);
        }
        if (why == Stop.REFUSED && !ShulkerAccessClient.explained()
                || why == Stop.INTERRUPTED && pendingWork) {
            ShulkerAccessClient.tell(why == Stop.REFUSED ? ShulkerAccessTexts.GESTURE_REFUSED
                    : ShulkerAccessTexts.GESTURE_INTERRUPTED);
        }
        if (retryAt >= 0) recoveryStops++;
        stops++;
        skipped += QUEUE.size();
        QUEUE.clear();
        awaiting = -1;
        observing = false;
        clearRecovery();
        if (mode != Mode.NONE) {
            mode = Mode.STOPPED;
        }
    }

    // ---- State ----

    /** Starts a gesture on {@code on}'s box: its menu, its source and the changes already accounted for. */
    private static void begin(AbstractContainerScreen<?> on, int box) {
        screen = on;
        menu = on.getMenu();
        boxSlot = box;
        source = menu.getSlot(box).getItem();
        external = ShulkerAccessClient.externalChanges();
        observations = 0;
        panelClick = false;
        clearRecovery();
        MOVED.clear();
    }

    private static void enqueue(Kind kind, Target target) {
        if (QUEUE.size() >= MAX_QUEUE) {
            skipped++;
            return;
        }
        boolean match = mode == Mode.SHIFT_COLLECT || mode == Mode.SHIFT_COLLECT_PENDING;
        QUEUE.add(new Step(kind, target, match, null, intendedFor(kind, target)));
    }

    /** What a step made now is meant to move (Q-SA34-1): the cursor's stack or the target's, as a copy. */
    private static ItemStack intendedFor(Kind kind, Target target) {
        return switch (kind) {
            case PLACE_ONE, PLAIN_LEFT, COLLECT -> menu.getCarried().copy();
            case QUICK_MOVE, PUSH_ONE, PULL_ONE -> item(screen, boxSlot, target).copy();
            default -> null;
        };
    }

    /** The same parent menu on the current screen, the same box in its slot, and interactive access. */
    private static boolean ready() {
        Minecraft mc = Minecraft.getInstance();
        return screen != null && ClientEra.screen(mc) == screen && mc.player != null && mc.player.containerMenu == menu
                && ShulkerAccessHooks.access(boxSlot) == ContainerViews.Access.WRITABLE
                && sameBox(menu.getSlot(boxSlot).getItem())
                && (!panelClick || ShulkerAccessHooks.panelShows(screen, boxSlot));
    }

    /** The gesture's screen or menu is gone (closed by the player): stopping needs no message. */
    private static boolean closed() {
        Minecraft mc = Minecraft.getInstance();
        return screen == null || ClientEra.screen(mc) != screen || mc.player == null || mc.player.containerMenu != menu;
    }

    private static boolean sameBox(ItemStack now) {
        return now == source || ShulkerAccessHooks.isBox(now) && ItemStack.isSameItem(source, now)
                && source.getComponentsPatch().forget(t -> t == net.minecraft.core.component.DataComponents.CONTAINER)
                        .equals(now.getComponentsPatch().forget(
                                t -> t == net.minecraft.core.component.DataComponents.CONTAINER));
    }

    /** The gesture's box's 27 cells as synchronized now. */
    private static List<ItemStack> cells() {
        return ShulkerPanel.contents(menu.getSlot(boxSlot).getItem());
    }

    /** A box cell or a player storage slot under the point; null elsewhere. */
    private static Target target(AbstractContainerScreen<?> on, double x, double y) {
        int cell = ContainerViews.innerAt(on, x, y);
        if (cell >= 0) {
            return new Target(cell, null);
        }
        Slot slot = SlotLookup.at((ContainerScreenSlotsAccessor) on, x, y);
        if (slot == null || !(slot.container instanceof Inventory) || slot.getContainerSlot() >= Inventory.INVENTORY_SIZE
                || !slot.isActive()) {
            return null;
        }
        return new Target(-1, slot);
    }

    private static boolean sameTarget(Target a, Target b) {
        return a == null ? b == null : b != null && a.cell() == b.cell() && a.slot() == b.slot();
    }

    private static ItemStack item(AbstractContainerScreen<?> on, int box, Target t) {
        return t.box() ? ShulkerPanel.contents(on.getMenu().getSlot(box).getItem()).get(t.cell()) : t.slot().getItem();
    }

    private static boolean accepts(AbstractContainerScreen<?> on, int box, Target t, ItemStack carried) {
        return t.box() ? carried.getItem().canFitInsideContainerItems() && fitsOne(item(on, box, t), carried)
                : acceptsOne(t.slot(), carried);
    }

    /** Whether a box cell takes one more of the item (the box's own limits). */
    private static boolean fitsOne(ItemStack there, ItemStack carried) {
        if (!carried.getItem().canFitInsideContainerItems()) return false;
        if (there.isEmpty()) return true;
        return ItemStack.isSameItemSameComponents(there, carried)
                && there.getCount() < Math.min(there.getMaxStackSize(), unified.protocol.shulker.ShulkerPlanner.CONTAINER_LIMIT);
    }

    private static boolean acceptsOne(Slot slot, ItemStack carried) {
        if (!slot.mayPlace(carried)) return false;
        ItemStack in = slot.getItem();
        return in.isEmpty() || ItemStack.isSameItemSameComponents(in, carried)
                && in.getCount() < Math.min(slot.getMaxStackSize(carried), in.getMaxStackSize());
    }

    // ---- Development ----

    /** Development only: {steps sent, steps skipped, gestures stopped, fresh observations asked for}. */
    static long[] countersForDevelopment() {
        return new long[] {sent, skipped, stops, observed, recovered, exhausted, recoveryStops};
    }

    static void resetForDevelopment() {
        sent = 0;
        skipped = 0;
        stops = 0;
        observed = 0;
        recovered = 0;
        exhausted = 0;
        recoveryStops = 0;
    }

    /** Development only: holds a step waiting after a {@code BUSY} until released (SA4.1 tests). */
    static void holdRecoveryForDevelopment(boolean on) {
        holdRecovery = on;
    }
}
