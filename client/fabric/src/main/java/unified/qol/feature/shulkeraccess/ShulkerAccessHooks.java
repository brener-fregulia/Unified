package unified.qol.feature.shulkeraccess;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.rendering.v1.ClientTooltipComponentCallback;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import unified.client.era.ClientEra;
import unified.protocol.shulker.ShulkerAccessLimits;
import unified.protocol.shulker.ShulkerAmount;
import unified.protocol.shulker.ShulkerOp;
import unified.qol.core.SettingsSnapshot;
import unified.qol.core.companion.CompanionClient;
import unified.qol.core.era.EraGui;
import unified.qol.core.era.SlotLookup;
import unified.qol.core.gui.ContainerViews;
import unified.qol.core.item.ShulkerSelection;
import unified.qol.mixin.ContainerScreenSlotsAccessor;

/**
 * Shulker Access input and drawing on container screens (shulker-access-v1.md §10, gestures §10.5, SA2).
 *
 * <p>Every listener runs in an {@link #EARLY} phase, before Inventory Mouse Tweaks, Inventory Sort and vanilla, and
 * consumes an event only when Shulker Access handles it (SA1 F5). Without the server's grant, with the feature or the
 * gesture's setting off, or outside an eligible box, nothing is consumed and every other handler runs as before.
 *
 * <ul>
 *   <li><b>Alt + wheel</b> over an eligible box: selects a filled inner slot (shown in Shulker Preview's grid).</li>
 *   <li><b>Alt + left-click</b> over the box: extracts the selection to the empty cursor (Alt + right-click: half).</li>
 *   <li><b>Alt + right-click</b> over the box with a cursor stack: inserts it into the first fitting slots.</li>
 *   <li><b>Middle-click</b> over the box: opens or closes the panel, except where vanilla's own middle-click applies
 *       (creative pick, empty cursor), which keeps it; there <b>Alt + middle-click</b> opens the panel.</li>
 *   <li>In the panel: left-click takes, places, merges or swaps; right-click takes half or places one; Shift + left
 *       click moves the stack to the inventory; Alt + Shift + left-click on a parent slot moves it into the box.</li>
 *   <li><b>Escape</b> closes the panel before the parent.</li>
 * </ul>
 */
public final class ShulkerAccessHooks {
    /** Runs before {@link Event#DEFAULT_PHASE}, where Mouse Tweaks and Inventory Sort listen. */
    static final Identifier EARLY = Identifier.fromNamespaceAndPath("qol_unified", "shulker_access");
    private static final int LEFT = InputConstants.MOUSE_BUTTON_LEFT;
    private static final int RIGHT = InputConstants.MOUSE_BUTTON_RIGHT;
    private static final int MIDDLE = InputConstants.MOUSE_BUTTON_MIDDLE;

    private static ShulkerPanel panel;
    /** Buttons whose press Shulker Access consumed: their drag and release are consumed too. */
    private static final java.util.Set<Integer> CONSUMED = new java.util.HashSet<>();
    /** Buttons pressed on the current screen and not yet released (both eras; MouseHandler differs). */
    private static final java.util.Set<Integer> DOWN = new java.util.HashSet<>();
    private static boolean installed;

    private ShulkerAccessHooks() {
    }

    static void install() {
        if (installed) {
            return;
        }
        installed = true;
        ClientTooltipComponentCallback.EVENT.register(data ->
                data instanceof ShulkerSelection.Indicator indicator ? new SelectionTooltip(indicator) : null);
        CompanionClient.wantForShulkerAccess(() -> ShulkerAccessFeature.activeSettings() != null);
        CompanionClient.shulkerSink(ShulkerAccessClient::receive);
        // Inventory Tabs (SA3.1) shows a parent's box in place of its grid; its input reaches this engine only.
        ContainerViews.install();
        ContainerViews.pendingProbe(ShulkerAccessClient::pendingFor);
        ContainerViews.sourceChangedProbe(ShulkerAccessClient::sourceChanged);
        ContainerViews.accessProbe(ShulkerAccessHooks::access);
        ContainerViews.availabilityProbe(ShulkerAccessHooks::availability, slot -> !ShulkerAccessClient.boxRefused(slot));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            ShulkerAccessClient.follow();
            ViewGestures.pump();
            if (ClientEra.screen(mc) instanceof AbstractContainerScreen<?> shown && writable()) {
                var view = ContainerViews.active(shown);
                if (view != null) ShulkerAccessClient.prefetchOnce(view.boxSlot());
            }
            if (panel != null && (ClientEra.screen(mc) != panel.screen || !stillOpen(panel))) {
                close();
            }
            if (altDown() && ClientEra.screen(mc) instanceof AbstractContainerScreen<?> screen
                    && !(screen instanceof CreativeModeInventoryScreen)
                    && enabled(ShulkerAccessSettings.QUICK_ACCESS)) {
                int[] at = mouse();
                int index = boxAt(screen, at[0], at[1]);
                if (index >= 0 && (panel == null || !panel.covers(at[0], at[1]))) {
                    ItemStack box = screen.getMenu().getSlot(index).getItem();
                    ShulkerSelection.select(box, selection(box));
                } else {
                    ShulkerSelection.clear();
                }
            } else {
                ShulkerSelection.clear();
            }
        });
        ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
            if (!(screen instanceof AbstractContainerScreen<?> container)
                    || screen instanceof CreativeModeInventoryScreen) {
                return;
            }
            if (panel != null && panel.screen == container) {
                panel = panel.replace(); // a resize places it again; it closes if it no longer fits
            }
            ViewGestures.cancel(); // a re-initialized screen never replays a gesture's remaining steps
            var click = ScreenMouseEvents.allowMouseClick(screen);
            click.addPhaseOrdering(EARLY, Event.DEFAULT_PHASE);
            click.addPhaseOrdering(EARLY, ContainerViews.PHASE);
            click.register(EARLY, (s, event) -> {
                boolean others = DOWN.stream().anyMatch(b -> b != event.button());
                DOWN.add(event.button());
                // SA3.4: vanilla's double-click over a shown box, recognized even while the first press's pickup is in
                // flight; never vanilla's PICKUP_ALL, which would reach the hidden parent.
                var shownView = ContainerViews.active(container);
                if (shownView != null && access(shownView.boxSlot()) == ContainerViews.Access.WRITABLE && !others
                        && ViewGestures.doublePress(container, shownView.boxSlot(), event.x(), event.y(), event.button(),
                                event.hasShiftDown() || mc.hasShiftDown())) {
                    consume(event.button());
                    return false;
                }
                if (holding(container)) {
                    consume(event.button());
                    return false; // one outstanding mutation per menu: vanilla and other features wait too
                }
                // The event's modifiers, or the keyboard state behind them (the same keys; simulated input in
                // tests sets only the latter).
                boolean handled = press(container, event.x(), event.y(), event.button(),
                        event.hasShiftDown() || mc.hasShiftDown(), event.hasAltDown() || altDown(), others);
                if (!handled) ShulkerAccessClient.forgetTokens();
                return !handled;
            });
            var drag = ScreenMouseEvents.allowMouseDrag(screen);
            drag.addPhaseOrdering(EARLY, Event.DEFAULT_PHASE);
            drag.addPhaseOrdering(EARLY, ContainerViews.PHASE);
            drag.register(EARLY, (s, event, dx, dy) -> !ViewGestures.drag(container, event.x(), event.y(), event.button())
                    && !CONSUMED.contains(event.button()) && !holding(container));
            var release = ScreenMouseEvents.allowMouseRelease(screen);
            release.addPhaseOrdering(EARLY, Event.DEFAULT_PHASE);
            release.addPhaseOrdering(EARLY, ContainerViews.PHASE);
            release.register(EARLY, (s, event) -> {
                DOWN.remove(event.button());
                boolean gesture = ViewGestures.release(container, event.button());
                return !CONSUMED.remove(event.button()) && !gesture;
            });
            var scroll = ScreenMouseEvents.allowMouseScroll(screen);
            scroll.addPhaseOrdering(EARLY, Event.DEFAULT_PHASE);
            scroll.addPhaseOrdering(EARLY, ContainerViews.PHASE);
            // The selection is client state, never a mutation, so it moves even while a request is in flight; any
            // other wheel use waits then (Mouse Tweaks' wheel transfer clicks).
            scroll.register(EARLY, (s, x, y, h, v) -> !scroll(container, x, y, v) && !holding(container));
            var key = ScreenKeyboardEvents.allowKeyPress(screen);
            key.addPhaseOrdering(EARLY, Event.DEFAULT_PHASE);
            key.addPhaseOrdering(EARLY, ContainerViews.PHASE);
            key.register(EARLY, (s, event) -> {
                if (panel != null && panel.screen == container && event.isEscape()) {
                    close(); // Escape closes the panel first, never the parent with it
                    return false;
                }
                // SA5: while the player types in a text field, a digit or the drop letter is text, not a slot key.
                boolean typing = container.getFocused() instanceof net.minecraft.client.gui.components.EditBox field
                        && field.isFocused();
                // SA5: the open panel owns the keys over it, like its presses: vanilla would act on the parent slot it
                // covers. Over one of its cells the swap keys work as in a tab; the drop key does nothing (SA5 gate).
                ShulkerPanel over = panel != null && panel.screen == container && stillOpen(panel) ? panel : null;
                if (!event.isEscape() && !typing && over != null && cellKey(mc, event)) {
                    int[] m = mouse();
                    if (over.covers(m[0], m[1])) {
                        int cell = over.innerAt(m[0], m[1]);
                        int button = swapButton(mc, event);
                        if (cell >= 0 && button >= 0 && ShulkerAccessClient.playerSwaps() && !holding(container)) {
                            swapKey(container, over.boxSlot, cell, button, true);
                        }
                        return false;
                    }
                }
                // Keys over a shown cell are never a parent click. SA3.5 (Q-SA34-2): the number keys and the offhand
                // key swap the cell with that hotbar slot or the offhand, under the negotiated extension. Without it,
                // and always for the drop key (no safe transaction boundary, docs/qa/sa5.md), they are consumed with
                // the view's notice.
                var view = ContainerViews.active(container);
                if (!event.isEscape() && !typing && view != null && cellKey(mc, event)) {
                    int[] m = mouse();
                    int cell = ContainerViews.innerAt(container, m[0], m[1]);
                    if (cell >= 0) {
                        int button = swapButton(mc, event);
                        if (button < 0 || !ShulkerAccessClient.playerSwaps()
                                || access(view.boxSlot()) != ContainerViews.Access.WRITABLE) {
                            ContainerViews.refused(container);
                        } else if (!holding(container) && !ViewGestures.running()) {
                            swapKey(container, view.boxSlot(), cell, button, false);
                        }
                        return false;
                    }
                }
                // While a request is in flight no key may change the menu (hotbar swaps, drops, sorting); Escape may
                // still close the parent, which discards the request's client state.
                return event.isEscape() || !holding(container);
            });
            EraGui.afterScreen(screen, (s, g) -> {
                ShulkerPanel p = panel;
                if (p != null && p.screen == container && stillOpen(p)) {
                    int[] m = mouse();
                    p.draw(g, m[0], m[1]);
                }
            });
            ScreenEvents.remove(screen).register(s -> {
                if (panel != null && panel.screen == container) {
                    close();
                }
                CONSUMED.clear();
                DOWN.clear();
                ShulkerSelection.clear();
                ViewGestures.cancel();
            });
        });
    }

    // ---- Eligibility ----

    static SettingsSnapshot settings() {
        return ShulkerAccessFeature.activeSettings();
    }

    private static boolean enabled(String setting) {
        SettingsSnapshot s = settings();
        return s != null && s.getBoolean(setting) && ShulkerAccessClient.available();
    }

    static boolean isBox(ItemStack stack) {
        return stack.getItem() instanceof BlockItem item && item.getBlock() instanceof ShulkerBoxBlock
                && stack.getCount() == 1 && !stack.has(DataComponents.CONTAINER_LOOT);
    }

    static boolean supportedParent(AbstractContainerMenu menu) {
        return menu instanceof InventoryMenu || menu instanceof ChestMenu chest
                && (chest.getRowCount() == 3 || chest.getRowCount() == 6);
    }

    /** The parent's storage slots: the player's inventory and a chest menu's container (Q-SA2, Q-SA3). */
    static boolean storage(AbstractContainerMenu menu, Slot slot) {
        if (slot.container instanceof Inventory) {
            int i = slot.getContainerSlot();
            return i >= 0 && i < Inventory.INVENTORY_SIZE || i == Inventory.SLOT_OFFHAND;
        }
        return menu instanceof ChestMenu chest && slot.container == chest.getContainer();
    }

    /** The menu index of an eligible box under the point, or -1. */
    private static int boxAt(AbstractContainerScreen<?> screen, double x, double y) {
        AbstractContainerMenu menu = screen.getMenu();
        if (!supportedParent(menu)) {
            return -1;
        }
        Slot slot = SlotLookup.at((ContainerScreenSlotsAccessor) screen, x, y);
        if (slot == null || !storage(menu, slot) || !isBox(slot.getItem())) {
            return -1;
        }
        return slot.index;
    }

    private static boolean stillOpen(ShulkerPanel p) {
        AbstractContainerMenu menu = p.screen.getMenu();
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.containerMenu == menu && p.boxSlot < menu.slots.size()
                && isBox(menu.getSlot(p.boxSlot).getItem()) && enabled(ShulkerAccessSettings.PANEL);
    }

    /** Shulker Access may write here: the feature is on and the server granted it on this connection. */
    static boolean writable() {
        return settings() != null && ShulkerAccessClient.available();
    }

    /** Whether a parent's box shown by Inventory Tabs can be changed now, and why not (its lock, SA3.2). */
    public static ContainerViews.Access access(int slot) {
        if (settings() == null) return ContainerViews.Access.READ_ONLY_OFF;
        if (!ShulkerAccessClient.available()) return ContainerViews.Access.READ_ONLY_SERVER;
        if (ShulkerAccessClient.storageRefused(slot)) return ContainerViews.Access.READ_ONLY_STORAGE;
        return ContainerViews.Access.WRITABLE;
    }

    /**
     * Interactive access on a parent (SA3.3): the feature on, the server's grant on this connection (capability,
     * a schema safe for this connection, policy and permission), no fault, and the parent's storage confirmed by
     * the server's first answer, which a probe for {@code probe} asks for while unknown.
     */
    static ContainerViews.Availability availability(AbstractContainerScreen<?> screen, int probe) {
        Minecraft mc = Minecraft.getInstance();
        if (!writable() || mc.player == null || mc.player.containerMenu != screen.getMenu()) {
            return ContainerViews.Availability.UNAVAILABLE;
        }
        return switch (ShulkerAccessClient.parentState()) {
            case CONFIRMED -> ContainerViews.Availability.AVAILABLE;
            case REFUSED -> ContainerViews.Availability.UNAVAILABLE;
            case UNKNOWN -> {
                if (probe >= 0) ShulkerAccessClient.prefetchOnce(probe);
                yield ContainerViews.Availability.PENDING;
            }
        };
    }

    private static boolean altDown() {
        return Minecraft.getInstance().hasAltDown();
    }

    private static int[] mouse() {
        Minecraft mc = Minecraft.getInstance();
        return new int[] {(int) mc.mouseHandler.getScaledXPos(mc.getWindow()),
                (int) mc.mouseHandler.getScaledYPos(mc.getWindow())};
    }

    // ---- Input ----

    /**
     * Whether a Shulker Access request is in flight for this screen's menu. Until it completes, every press, drag,
     * wheel and key (but Escape) on the screen is consumed, so no vanilla click and no other feature changes the
     * menu between what the player observed and what the server checks (correction 3): a vanilla click the client
     * predicted correctly does not advance the server's state id, so the state id alone could not reveal it.
     */
    static boolean holding(AbstractContainerScreen<?> screen) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.containerMenu == screen.getMenu()
                && (ShulkerAccessClient.busy() || ViewGestures.running());
    }

    /** No other button held and no vanilla drag in progress: nothing else is changing the menu right now. */
    private static boolean quiet(AbstractContainerScreen<?> screen, boolean otherButtons) {
        return !otherButtons && !((ContainerScreenSlotsAccessor) screen).qolUnified$isQuickCrafting();
    }

    /** Returns true when Shulker Access consumed the press. */
    static boolean press(AbstractContainerScreen<?> screen, double x, double y, int button, boolean shift,
            boolean alt, boolean otherButtons) {
        ShulkerPanel p = panel != null && panel.screen == screen ? panel : null;
        if (p != null && !stillOpen(p)) {
            close();
            p = null;
        }
        if (p != null && p.covers(x, y)) {
            consume(button);
            int inner = p.innerAt(x, y);
            if (inner >= 0 && !ShulkerAccessClient.busy() && quiet(screen, otherButtons)) {
                boxClick(screen, p.boxSlot, p.box(), inner, button, shift, true);
            }
            return true; // the panel owns every press inside it, so a covered parent slot never sees one
        }
        var view = ContainerViews.active(screen);
        if (view != null) {
            return viewPress(screen, view.boxSlot(), x, y, button, shift, otherButtons);
        }
        int box = boxAt(screen, x, y);
        if (button == MIDDLE && box >= 0 && (alt || !vanillaMiddleClick(screen))
                && ContainerViews.select(screen, box)) {
            consume(button); // a parent's own box opens its tab (SA3.1), never the floating panel
            close();
            return true;
        }
        if (button == MIDDLE && box >= 0 && enabled(ShulkerAccessSettings.PANEL)
                && (alt || !vanillaMiddleClick(screen))) {
            consume(button);
            if (p != null && p.boxSlot == box) {
                close();
            } else {
                panel = ShulkerPanel.open(screen, box);
                if (panel != null) {
                    ShulkerAccessClient.prefetch(box);
                }
            }
            return true;
        }
        if (p != null && alt && shift && button == LEFT) {
            Slot slot = SlotLookup.at((ContainerScreenSlotsAccessor) screen, x, y);
            if (slot != null && slot.index != p.boxSlot && slot.hasItem() && storage(screen.getMenu(), slot)
                    && slot.getItem().getItem().canFitInsideContainerItems() && screen.getMenu().getCarried().isEmpty()
                    && quiet(screen, otherButtons)
                    && (ViewGestures.click(screen, p.boxSlot, ShulkerOp.QUICK_MOVE_IN, ShulkerAccessLimits.AUTO_SLOT,
                            slot, ShulkerAmount.ALL, true)
                            || ShulkerAccessClient.act(ShulkerAccessClient.observe(p.boxSlot, ShulkerOp.QUICK_MOVE_IN,
                                    ShulkerAccessLimits.AUTO_SLOT, slot.index, ShulkerAmount.ALL)))) {
                consume(button);
                return true;
            }
            return false;
        }
        if (alt && !shift && box >= 0 && (button == LEFT || button == RIGHT)
                && enabled(ShulkerAccessSettings.QUICK_ACCESS) && quiet(screen, otherButtons)
                && quickClick(screen, box, button)) {
            consume(button);
            return true;
        }
        return false;
    }

    /** Vanilla's middle-click on a slot: the creative pick (CLONE) with an empty cursor and the pick key on it. */
    private static boolean vanillaMiddleClick(AbstractContainerScreen<?> screen) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.hasInfiniteMaterials() && screen.getMenu().getCarried().isEmpty();
    }

    private static void consume(int button) {
        CONSUMED.add(button);
    }

    /**
     * A press while a parent's box is shown in place of its grid (SA3.1). Without access the view stays read-only and
     * {@link ContainerViews} consumes the press. With access, every press inside the grid belongs to the box; Shift +
     * left-click on a player inventory stack moves it into the box instead of the hidden parent storage.
     */
    private static boolean viewPress(AbstractContainerScreen<?> screen, int boxSlot, double x, double y, int button,
            boolean shift, boolean otherButtons) {
        if (access(boxSlot) != ContainerViews.Access.WRITABLE) {
            return false; // read-only: ContainerViews consumes the press and shows why
        }
        ItemStack box = screen.getMenu().getSlot(boxSlot).getItem();
        // Mouse Tweaks' gestures (SA3.3): right-drag, collection and Shift-drag over the box and the inventory.
        if (quiet(screen, otherButtons) && ViewGestures.press(screen, boxSlot, x, y, button, shift)) {
            consume(button);
            return true;
        }
        if (ContainerViews.covers(screen, x, y)) {
            consume(button);
            int inner = ContainerViews.innerAt(screen, x, y);
            if (inner >= 0 && !ShulkerAccessClient.busy() && quiet(screen, otherButtons)) {
                boxClick(screen, boxSlot, box, inner, button, shift, false);
            }
            return true;
        }
        Slot slot = SlotLookup.at((ContainerScreenSlotsAccessor) screen, x, y);
        if (!shift || slot == null || !(slot.container instanceof Inventory) || !slot.hasItem()) {
            return false;
        }
        consume(button);
        if (button == LEFT && storage(screen.getMenu(), slot) && slot.getItem().getItem().canFitInsideContainerItems()
                && screen.getMenu().getCarried().isEmpty() && quiet(screen, otherButtons)
                && !ViewGestures.click(screen, boxSlot, ShulkerOp.QUICK_MOVE_IN, ShulkerAccessLimits.AUTO_SLOT, slot,
                        ShulkerAmount.ALL, false)) {
            ShulkerAccessClient.act(ShulkerAccessClient.observe(boxSlot, ShulkerOp.QUICK_MOVE_IN,
                    ShulkerAccessLimits.AUTO_SLOT, slot.index, ShulkerAmount.ALL));
        }
        return true; // never a vanilla move into the hidden parent storage
    }

    private static void boxClick(AbstractContainerScreen<?> screen, int boxSlot, ItemStack box, int inner,
            int button, boolean shift, boolean inPanel) {
        ItemStack cursor = screen.getMenu().getCarried();
        ItemStack there = ShulkerPanel.contents(box).get(inner);
        ShulkerOp op;
        ShulkerAmount amount;
        if (shift && button == LEFT) {
            if (there.isEmpty()) {
                return;
            }
            op = ShulkerOp.QUICK_MOVE_OUT;
            amount = ShulkerAmount.ALL;
        } else if (button == LEFT || button == RIGHT) {
            boolean right = button == RIGHT;
            if (cursor.isEmpty()) {
                if (there.isEmpty()) {
                    return;
                }
                op = ShulkerOp.EXTRACT;
                amount = right ? ShulkerAmount.HALF : ShulkerAmount.ALL;
            } else if (there.isEmpty() || ItemStack.isSameItemSameComponents(there, cursor)) {
                op = ShulkerOp.INSERT;
                amount = right ? ShulkerAmount.ONE : ShulkerAmount.ALL;
            } else {
                op = ShulkerOp.SWAP;
                amount = ShulkerAmount.ALL;
            }
        } else {
            return;
        }
        // SA4.1: sent now under a held revision, the click runs as a one-step gesture and recovers from BUSY.
        if (ViewGestures.click(screen, boxSlot, op, inner, null, amount, inPanel)) {
            return;
        }
        ShulkerAccessClient.act(ShulkerAccessClient.observe(boxSlot, op, inner, 0, amount));
    }

    /** SA4.1: whether the floating panel is open on {@code screen} for the box at {@code boxSlot}. */
    static boolean panelShows(AbstractContainerScreen<?> screen, int boxSlot) {
        ShulkerPanel p = panel;
        return p != null && p.screen == screen && p.boxSlot == boxSlot && stillOpen(p);
    }

    private static boolean quickClick(AbstractContainerScreen<?> screen, int box, int button) {
        ItemStack cursor = screen.getMenu().getCarried();
        ItemStack stack = screen.getMenu().getSlot(box).getItem();
        if (!cursor.isEmpty()) {
            return button == RIGHT && (ViewGestures.insertAuto(screen, box)
                    || ShulkerAccessClient.act(ShulkerAccessClient.observe(box, ShulkerOp.INSERT,
                            ShulkerAccessLimits.AUTO_SLOT, 0, ShulkerAmount.ALL)));
        }
        int selected = selection(stack);
        ShulkerAmount amount = button == RIGHT ? ShulkerAmount.HALF : ShulkerAmount.ALL;
        // SA5: like a cell click, sent now under a held revision it recovers from BUSY.
        return ShulkerSelection.visible(stack, selected)
                && (ViewGestures.click(screen, box, ShulkerOp.EXTRACT, selected, null, amount, false)
                        || ShulkerAccessClient.act(ShulkerAccessClient.observe(box, ShulkerOp.EXTRACT, selected, 0, amount)));
    }

    /** The current selection of {@code box}, starting on its first filled slot. */
    private static int selection(ItemStack box) {
        int s = ShulkerSelection.of(box);
        var items = ShulkerPanel.contents(box);
        if (s >= 0 && !items.get(s).isEmpty()) {
            return s;
        }
        for (int i = 0; i < items.size(); i++) {
            if (!items.get(i).isEmpty()) {
                return i;
            }
        }
        return -1;
    }

    /** Returns true when Shulker Access consumed the wheel. */
    static boolean scroll(AbstractContainerScreen<?> screen, double x, double y, double vertical) {
        if (panel != null && panel.screen == screen && panel.covers(x, y)) {
            return true; // nothing under the panel scrolls (Mouse Tweaks' wheel transfer included)
        }
        var view = ContainerViews.active(screen);
        if (view != null) {
            // SA3.4: Mouse Tweaks' wheel transfers over a shown box are single-item transfers (Q-SA33-1) through this
            // engine; without the negotiated extension, or without access, they are refused with the view's notice.
            boolean writable = access(view.boxSlot()) == ContainerViews.Access.WRITABLE;
            if (writable && ViewGestures.scroll(screen, view.boxSlot(), x, y, vertical)) return true;
            var gestures = unified.qol.core.gui.InventoryGestureSettings.current();
            Slot slot = SlotLookup.at((ContainerScreenSlotsAccessor) screen, x, y);
            boolean wheel = gestures != null && gestures.wheelTransfer();
            boolean over = ContainerViews.covers(screen, x, y)
                    || slot != null && slot.container instanceof Inventory && slot.hasItem();
            if (over && wheel && !writable) ContainerViews.refused(screen);
            if (ContainerViews.covers(screen, x, y) || over && wheel) return true;
        }
        if (!altDown() || !enabled(ShulkerAccessSettings.QUICK_ACCESS)) {
            return false;
        }
        int box = boxAt(screen, x, y);
        if (box < 0) {
            return false;
        }
        ItemStack stack = screen.getMenu().getSlot(box).getItem();
        var items = ShulkerPanel.contents(stack);
        java.util.List<Integer> filled = new java.util.ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            if (!items.get(i).isEmpty()) {
                filled.add(i);
            }
        }
        if (filled.isEmpty()) {
            ShulkerSelection.clear();
            return true;
        }
        int current = filled.indexOf(selection(stack));
        int next = Math.floorMod(current + (vertical < 0 ? 1 : -1), filled.size());
        ShulkerSelection.select(stack, filled.get(next));
        ShulkerAccessClient.prefetch(box);
        return true; // consumed, like the bundle's wheel
    }

    /** A hotbar number key, the offhand swap key or the drop key (vanilla's slot keys). */
    /** SA3.5: vanilla's swap button for a key: 0-8 for the hotbar keys, 40 for the offhand key, else -1. */
    private static int swapButton(Minecraft mc, net.minecraft.client.input.KeyEvent event) {
        if (mc.options.keySwapOffhand.matches(event)) return Inventory.SLOT_OFFHAND;
        for (int i = 0; i < mc.options.keyHotbarSlots.length; i++) {
            if (mc.options.keyHotbarSlots[i].matches(event)) return i;
        }
        return -1;
    }

    /**
     * SA3.5 (Q-SA34-2): a number key or the offhand key over a shown cell, like vanilla's swap: only with an empty
     * cursor, never when both sides are empty, never with the shown box itself in that hotbar slot. The server plans
     * and checks the exchange; nothing is split or dropped.
     */
    private static void swapKey(AbstractContainerScreen<?> screen, int boxSlot, int cell, int button,
            boolean inPanel) {
        Minecraft mc = Minecraft.getInstance();
        AbstractContainerMenu menu = screen.getMenu();
        if (mc.player == null || !menu.getCarried().isEmpty()) {
            return; // vanilla swaps only with an empty cursor
        }
        Inventory inventory = mc.player.getInventory();
        ItemStack held = inventory.getItem(button);
        ItemStack there = ShulkerPanel.contents(menu.getSlot(boxSlot).getItem()).get(cell);
        if (held.isEmpty() && there.isEmpty()) {
            return;
        }
        Slot boxHolder = menu.getSlot(boxSlot);
        if (button != Inventory.SLOT_OFFHAND && boxHolder.container == inventory && boxHolder.getContainerSlot() == button
                || !held.isEmpty() && !held.getItem().canFitInsideContainerItems()) {
            ContainerViews.refused(screen);
            return;
        }
        if (!ViewGestures.swap(screen, boxSlot, cell, button, inPanel)) { // SA5: BUSY recovery, like a cell click
            ShulkerAccessClient.act(ShulkerAccessClient.observe(boxSlot, ShulkerOp.SWAP_PLAYER, cell, button,
                    ShulkerAmount.ALL));
        }
    }

    private static boolean cellKey(Minecraft mc, net.minecraft.client.input.KeyEvent event) {
        if (mc.options.keySwapOffhand.matches(event) || mc.options.keyDrop.matches(event)) return true;
        for (var key : mc.options.keyHotbarSlots) {
            if (key.matches(event)) return true;
        }
        return false;
    }

    static void close() {
        panel = null;
    }

    // ---- Development ----

    /** Development only: whether a Mouse Tweaks gesture over a shown box still has steps to carry out. */
    public static boolean gestureRunningForDevelopment() {
        return ViewGestures.running();
    }

    /**
     * Development only: {steps sent, steps skipped, gestures stopped, fresh observations asked for} of the gestures
     * over shown boxes.
     */
    public static long[] gestureCountersForDevelopment() {
        return ViewGestures.countersForDevelopment();
    }

    /** Development only (SA4.1): holds a gesture step waiting after a BUSY until released. */
    public static void holdGestureRecoveryForDevelopment(boolean on) {
        ViewGestures.holdRecoveryForDevelopment(on);
    }

    /** Development only (SA4.1): whether a click on the box at {@code slot} would be sent now, under a held revision. */
    public static boolean canActNowForDevelopment(int slot) {
        return ShulkerAccessClient.canActNow(slot);
    }

    /** Development only (SA4.1): whether a gesture step is waiting for its retry after a BUSY. */
    public static boolean gestureRecoveringForDevelopment() {
        return ViewGestures.recovering();
    }

    public static void resetGesturesForDevelopment() {
        ViewGestures.resetForDevelopment();
    }

    /** Development only: the open panel's placement, or null. */
    public static String panelPlacementForDevelopment() {
        ShulkerPanel p = panel;
        return p == null ? null : p.placement.name();
    }

    /** Development only: the open panel's rectangle {x, y, w, h}, or null. */
    public static int[] panelRectForDevelopment() {
        ShulkerPanel p = panel;
        return p == null ? null : new int[] {p.rect.x(), p.rect.y(), p.rect.width(), p.rect.height()};
    }
}
