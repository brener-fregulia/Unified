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
import unified.protocol.shulker.ShulkerAccessLimits;
import unified.protocol.shulker.ShulkerAmount;
import unified.protocol.shulker.ShulkerOp;
import unified.qol.core.SettingsSnapshot;
import unified.qol.core.companion.CompanionClient;
import unified.qol.core.era.EraGui;
import unified.qol.core.era.SlotLookup;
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
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            ShulkerAccessClient.follow();
            if (panel != null && (mc.gui.screen() != panel.screen || !stillOpen(panel))) {
                close();
            }
            if (altDown() && mc.gui.screen() instanceof AbstractContainerScreen<?> screen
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
            var click = ScreenMouseEvents.allowMouseClick(screen);
            click.addPhaseOrdering(EARLY, Event.DEFAULT_PHASE);
            click.register(EARLY, (s, event) -> {
                boolean others = DOWN.stream().anyMatch(b -> b != event.button());
                DOWN.add(event.button());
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
            drag.register(EARLY, (s, event, dx, dy) -> !CONSUMED.contains(event.button()) && !holding(container));
            var release = ScreenMouseEvents.allowMouseRelease(screen);
            release.addPhaseOrdering(EARLY, Event.DEFAULT_PHASE);
            release.register(EARLY, (s, event) -> {
                DOWN.remove(event.button());
                return !CONSUMED.remove(event.button());
            });
            var scroll = ScreenMouseEvents.allowMouseScroll(screen);
            scroll.addPhaseOrdering(EARLY, Event.DEFAULT_PHASE);
            // The selection is client state, never a mutation, so it moves even while a request is in flight; any
            // other wheel use waits then (Mouse Tweaks' wheel transfer clicks).
            scroll.register(EARLY, (s, x, y, h, v) -> !scroll(container, x, y, v) && !holding(container));
            var key = ScreenKeyboardEvents.allowKeyPress(screen);
            key.addPhaseOrdering(EARLY, Event.DEFAULT_PHASE);
            key.register(EARLY, (s, event) -> {
                if (panel != null && panel.screen == container && event.isEscape()) {
                    close(); // Escape closes the panel first, never the parent with it
                    return false;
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
        return mc.player != null && mc.player.containerMenu == screen.getMenu() && ShulkerAccessClient.busy();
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
                panelClick(screen, p, inner, button, shift);
            }
            return true; // the panel owns every press inside it, so a covered parent slot never sees one
        }
        int box = boxAt(screen, x, y);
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
                    && ShulkerAccessClient.act(ShulkerAccessClient.observe(p.boxSlot, ShulkerOp.QUICK_MOVE_IN,
                            ShulkerAccessLimits.AUTO_SLOT, slot.index, ShulkerAmount.ALL))) {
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

    private static void panelClick(AbstractContainerScreen<?> screen, ShulkerPanel p, int inner, int button,
            boolean shift) {
        ItemStack cursor = screen.getMenu().getCarried();
        ItemStack there = ShulkerPanel.contents(p.box()).get(inner);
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
        ShulkerAccessClient.act(ShulkerAccessClient.observe(p.boxSlot, op, inner, 0, amount));
    }

    private static boolean quickClick(AbstractContainerScreen<?> screen, int box, int button) {
        ItemStack cursor = screen.getMenu().getCarried();
        ItemStack stack = screen.getMenu().getSlot(box).getItem();
        if (!cursor.isEmpty()) {
            return button == RIGHT && ShulkerAccessClient.act(ShulkerAccessClient.observe(box, ShulkerOp.INSERT,
                    ShulkerAccessLimits.AUTO_SLOT, 0, ShulkerAmount.ALL));
        }
        int selected = selection(stack);
        return ShulkerSelection.visible(stack, selected)
                && ShulkerAccessClient.act(ShulkerAccessClient.observe(box, ShulkerOp.EXTRACT, selected, 0,
                        button == RIGHT ? ShulkerAmount.HALF : ShulkerAmount.ALL));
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

    static void close() {
        panel = null;
    }

    // ---- Development ----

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
