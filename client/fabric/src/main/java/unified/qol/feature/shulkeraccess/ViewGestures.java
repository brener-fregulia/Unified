package unified.qol.feature.shulkeraccess;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayDeque;
import java.util.HashSet;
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
import unified.protocol.shulker.ShulkerAccessLimits;
import unified.protocol.shulker.ShulkerAmount;
import unified.protocol.shulker.ShulkerOp;
import unified.qol.core.era.SlotLookup;
import unified.qol.core.gui.ContainerViews;
import unified.qol.core.gui.InventoryGestureSettings;
import unified.qol.mixin.ContainerScreenSlotsAccessor;

/**
 * Inventory Mouse Tweaks' drag gestures over a Shulker Box shown by Inventory Tabs (inventory-tabs-v1.md SA3.3,
 * mouse-tweaks-v1.md §15), carried out by this feature's existing transaction engine. Each visit becomes one
 * Shulker Access operation for a box cell (INSERT one, EXTRACT into the cursor, QUICK_MOVE_OUT) or for a player slot
 * (QUICK_MOVE_IN into the box), or one vanilla click on a player slot (placing one item, collecting into the cursor).
 * Nothing ever addresses the hidden parent storage and no box cell is a vanilla parent click.
 *
 * <p><b>Sequencing.</b> One request at a time, as everywhere in Shulker Access. A visit made while a request is in
 * flight waits in a bounded queue. Every step is re-planned against the authoritative state when it is sent (cursor,
 * the box's synchronized contents, the slot), and skipped when it no longer applies. A box step is sent only under
 * the server observation that was current when the player made it, or under that observation's own chain of
 * confirmed writes (each OK result returns the next revision after the server's full synchronization): a step
 * intended before a newer observation (another player's change, an expiry, a vanilla click of this gesture on a
 * player slot) is dropped, never replayed under it. A refusal, an unknown outcome, a fault, a closed or changed menu,
 * a different box in the source slot or lost access stops the gesture and discards what is left. Steps keep
 * addressing the box the gesture started on, whichever tab is selected later.
 *
 * <p>Mouse Tweaks' wheel transfers move one item between the box and the player's inventory. Protocol V1 has no
 * single-item transfer between them, and composing one from vanilla clicks would need a mutation dispatched on an
 * observation reply, which schema 2 forbids; they are refused with the view's notice (inventory-tabs-v1.md SA3.3).
 */
final class ViewGestures {
    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified/shulker_access");
    private static final int LEFT = InputConstants.MOUSE_BUTTON_LEFT;
    private static final int RIGHT = InputConstants.MOUSE_BUTTON_RIGHT;
    /** The longest queue: a drag over every cell and player slot, then more visits are skipped. */
    static final int MAX_QUEUE = 64;

    private enum Mode {
        NONE, RIGHT_DRAG, COLLECT_PENDING, COLLECT, SHIFT_COLLECT_PENDING, SHIFT_COLLECT, SHIFT_DRAG, STOPPED
    }

    private enum Kind {
        /** Right-drag: one item from the cursor into the target. */
        PLACE_ONE,
        /** Left-drag collection: the target's matching stack into the cursor. */
        COLLECT,
        /** Shift-drag: the target's stack to the other side (box ↔ player inventory). */
        QUICK_MOVE,
        /** A collection press released without a drag: the plain left click. */
        PLAIN_LEFT
    }

    /** A box cell (cell ≥ 0) or a player slot of the parent menu. */
    private record Target(int cell, Slot slot) {
        boolean box() {
            return cell >= 0;
        }
    }

    /** {@code match}: the target must hold the cursor's item (Shift + collection). */
    private record Step(Kind kind, Target target, long generation, boolean match) {
    }

    private static Mode mode = Mode.NONE;
    private static int button = -1;
    private static AbstractContainerScreen<?> screen;
    private static AbstractContainerMenu menu;
    private static int boxSlot = -1;
    private static ItemStack source = ItemStack.EMPTY;
    private static Target pressed;
    private static Target last;
    private static final Set<Target> MOVED = new HashSet<>();
    private static final ArrayDeque<Step> QUEUE = new ArrayDeque<>();
    /** {@link ShulkerAccessClient#completions()} when this engine's request was sent; -1 when none is in flight. */
    private static long awaiting = -1;
    private static long sent;
    private static long skipped;
    private static long stops;

    private ViewGestures() {
    }

    // ---- Events from ShulkerAccessHooks (a writable view is shown on the screen) ----

    /** A press on a shown box's screen; true when a gesture took it. */
    static boolean press(AbstractContainerScreen<?> on, int box, double x, double y, int pressedButton,
            boolean shift) {
        InventoryGestureSettings settings = InventoryGestureSettings.current();
        if (settings == null || mode != Mode.NONE && mode != Mode.STOPPED) {
            return false;
        }
        Target target = target(on, x, y);
        if (target == null) {
            return false;
        }
        AbstractContainerMenu current = on.getMenu();
        ItemStack carried = current.getCarried();
        Mode next = null;
        if (pressedButton == RIGHT && settings.rmbDrag() && !carried.isEmpty() && accepts(on, box, target, carried)) {
            next = Mode.RIGHT_DRAG;
        } else if (pressedButton == LEFT && settings.lmbCollect() && !carried.isEmpty()
                && ItemStack.isSameItemSameComponents(item(on, box, target), carried)) {
            next = shift ? Mode.SHIFT_COLLECT_PENDING : Mode.COLLECT_PENDING;
        } else if (pressedButton == LEFT && settings.shiftDrag() && shift && carried.isEmpty()) {
            // Like Mouse Tweaks' own Shift-drag, it may start over an empty slot.
            next = Mode.SHIFT_DRAG;
        }
        if (next == null) {
            return false;
        }
        if (!QUEUE.isEmpty() || ShulkerAccessClient.busy()) {
            return true; // the previous gesture is still being carried out: this press is consumed, not queued
        }
        mode = next;
        button = pressedButton;
        screen = on;
        menu = current;
        boxSlot = box;
        source = current.getSlot(box).getItem();
        pressed = target;
        last = target;
        MOVED.clear();
        switch (next) {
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
        if (mode == Mode.STOPPED) {
            return true;
        }
        Target target = target(on, x, y);
        if (sameTarget(target, last)) {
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
        if (mode == Mode.COLLECT_PENDING) {
            enqueue(Kind.PLAIN_LEFT, pressed);
        } else if (mode == Mode.SHIFT_COLLECT_PENDING) {
            enqueue(Kind.QUICK_MOVE, pressed);
        }
        mode = Mode.NONE;
        button = -1;
        pump();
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
        MOVED.clear();
    }

    /** Whether a gesture still has steps to carry out (its input waits like any Shulker Access request). */
    static boolean running() {
        return !QUEUE.isEmpty() || awaiting >= 0;
    }

    // ---- Carrying out ----

    /** Sends the next step when nothing is in flight; called on every event and every client tick. */
    static void pump() {
        while (!QUEUE.isEmpty() || awaiting >= 0) {
            if (!ready()) {
                stop("the menu, the box or access changed");
                return;
            }
            if (ShulkerAccessClient.busy()) {
                return;
            }
            if (awaiting >= 0) {
                awaiting = -1;
                if (ShulkerAccessClient.lastForDevelopment() != ShulkerAccessClient.Last.OK) {
                    stop("the server refused a step");
                    return;
                }
            }
            Step step = QUEUE.poll();
            if (step == null) {
                return;
            }
            if (!run(step)) {
                skipped++;
            }
        }
    }

    /** Runs one step; false when it no longer applies or may not be sent (skipped). */
    private static boolean run(Step step) {
        Target t = step.target();
        ItemStack carried = menu.getCarried();
        if (!t.box() && step.kind() != Kind.QUICK_MOVE) {
            return vanilla(step.kind(), t.slot(), carried);
        }
        // A box operation (QUICK_MOVE on a player slot is QUICK_MOVE_IN): only under the observation it was intended
        // under, and with that observation's revision in hand.
        if (step.generation() != ShulkerAccessClient.generation() || !ShulkerAccessClient.hasToken(boxSlot)) {
            return false;
        }
        ShulkerAccessClient.Intent intent = intent(step, carried);
        if (intent == null) {
            return false;
        }
        long before = ShulkerAccessClient.completions();
        if (!ShulkerAccessClient.act(intent)) {
            stop("a step could not be sent");
            return false;
        }
        awaiting = before;
        sent++;
        return true;
    }

    /** The Shulker Access operation for a step, planned from what the player's client shows now; null to skip. */
    private static ShulkerAccessClient.Intent intent(Step step, ItemStack carried) {
        Kind kind = step.kind();
        Target t = step.target();
        if (!t.box()) {
            Slot slot = t.slot();
            boolean matches = !step.match() || ItemStack.isSameItemSameComponents(slot.getItem(), carried);
            if (!slot.hasItem() || !slot.getItem().getItem().canFitInsideContainerItems() || !matches) {
                return null;
            }
            return ShulkerAccessClient.observe(boxSlot, ShulkerOp.QUICK_MOVE_IN, ShulkerAccessLimits.AUTO_SLOT,
                    slot.index, ShulkerAmount.ALL);
        }
        ItemStack there = ShulkerPanel.contents(menu.getSlot(boxSlot).getItem()).get(t.cell());
        return switch (kind) {
            case PLACE_ONE -> !carried.isEmpty() && fitsOne(there, carried)
                    ? ShulkerAccessClient.observe(boxSlot, ShulkerOp.INSERT, t.cell(), 0, ShulkerAmount.ONE) : null;
            case COLLECT -> !carried.isEmpty() && !there.isEmpty() && ItemStack.isSameItemSameComponents(there, carried)
                    && carried.getCount() < carried.getMaxStackSize()
                    ? ShulkerAccessClient.observe(boxSlot, ShulkerOp.EXTRACT, t.cell(), 0, ShulkerAmount.ALL) : null;
            case QUICK_MOVE -> !there.isEmpty() && (!step.match() || ItemStack.isSameItemSameComponents(there, carried))
                    ? ShulkerAccessClient.observe(boxSlot, ShulkerOp.QUICK_MOVE_OUT, t.cell(), 0, ShulkerAmount.ALL)
                    : null;
            case PLAIN_LEFT -> carried.isEmpty() ? null
                    : there.isEmpty() || ItemStack.isSameItemSameComponents(there, carried)
                            ? ShulkerAccessClient.observe(boxSlot, ShulkerOp.INSERT, t.cell(), 0, ShulkerAmount.ALL)
                            : ShulkerAccessClient.observe(boxSlot, ShulkerOp.SWAP, t.cell(), 0, ShulkerAmount.ALL);
        };
    }

    /**
     * A vanilla click on a player slot, checked on the client's predicted state like Mouse Tweaks' own clicks. It
     * changes what the server observed, so the box revision held now is dropped: later box steps of this gesture
     * that were intended before it are skipped, and a new observation is asked for.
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
            stop("a vanilla click did not go as predicted");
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

    private static void stop(String why) {
        if (!QUEUE.isEmpty() || mode != Mode.NONE && mode != Mode.STOPPED) {
            LOGGER.debug("[shulker_access] a Mouse Tweaks gesture over a shown box stopped: {}", why);
        }
        stops++;
        skipped += QUEUE.size();
        QUEUE.clear();
        awaiting = -1;
        if (mode != Mode.NONE) {
            mode = Mode.STOPPED;
        }
    }

    // ---- State ----

    private static void enqueue(Kind kind, Target target) {
        if (QUEUE.size() >= MAX_QUEUE) {
            skipped++;
            return;
        }
        boolean match = mode == Mode.SHIFT_COLLECT || mode == Mode.SHIFT_COLLECT_PENDING;
        QUEUE.add(new Step(kind, target, ShulkerAccessClient.generation(), match));
    }

    /** The same parent menu on the current screen, the same box in its slot, and interactive access. */
    private static boolean ready() {
        Minecraft mc = Minecraft.getInstance();
        return screen != null && mc.gui.screen() == screen && mc.player != null && mc.player.containerMenu == menu
                && ShulkerAccessHooks.access(boxSlot) == ContainerViews.Access.WRITABLE
                && sameBox(menu.getSlot(boxSlot).getItem());
    }

    private static boolean sameBox(ItemStack now) {
        return now == source || ShulkerAccessHooks.isBox(now) && ItemStack.isSameItem(source, now)
                && source.getComponentsPatch().forget(t -> t == net.minecraft.core.component.DataComponents.CONTAINER)
                        .equals(now.getComponentsPatch().forget(
                                t -> t == net.minecraft.core.component.DataComponents.CONTAINER));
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

    /** Whether a box cell takes one more of the cursor's item (the box's own limits). */
    private static boolean fitsOne(ItemStack there, ItemStack carried) {
        if (!carried.getItem().canFitInsideContainerItems()) return false;
        if (there.isEmpty()) return true;
        return ItemStack.isSameItemSameComponents(there, carried)
                && there.getCount() < Math.min(there.getMaxStackSize(), ShulkerPlannerLimits.CONTAINER);
    }

    private static boolean acceptsOne(Slot slot, ItemStack carried) {
        if (!slot.mayPlace(carried)) return false;
        ItemStack in = slot.getItem();
        return in.isEmpty() || ItemStack.isSameItemSameComponents(in, carried)
                && in.getCount() < Math.min(slot.getMaxStackSize(carried), in.getMaxStackSize());
    }

    /** The planner's container limit, read once (unified.protocol.shulker.ShulkerPlanner#CONTAINER_LIMIT). */
    private static final class ShulkerPlannerLimits {
        static final int CONTAINER = unified.protocol.shulker.ShulkerPlanner.CONTAINER_LIMIT;
    }

    // ---- Development ----

    /** Development only: {steps sent, steps skipped, gestures stopped}. */
    static long[] countersForDevelopment() {
        return new long[] {sent, skipped, stops};
    }

    static void resetForDevelopment() {
        sent = 0;
        skipped = 0;
        stops = 0;
    }
}
