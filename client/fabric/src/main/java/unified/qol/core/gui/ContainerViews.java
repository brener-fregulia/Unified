package unified.qol.core.gui;

import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.IntPredicate;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import unified.qol.core.item.ClientItemContents;
import unified.qol.core.item.ContainerSearch;
import unified.qol.mixin.ContainerScreenLayoutAccessor;
import unified.qol.mixin.ContainerScreenSlotsAccessor;

/**
 * A Shulker Box shown in place of its parent's storage grid (inventory-tabs-v1.md §SA3.1). Client presentation only:
 * the parent menu stays the open, authoritative menu, nothing is predicted and no slot is written here.
 *
 * <p>While a view is shown, the parent's storage slots are <b>hidden</b>: {@code SlotHiddenMixin} makes
 * {@link Slot#isActive()} false for exactly those client slot objects, so vanilla neither draws, hovers, tooltips,
 * drags over nor clicks them, in both slot eras (26.3 screen lookup, 26.4 slot widgets). Inventory Search keeps
 * counting them through {@link #counted}. The box's 27 cells are drawn at the first 27 parent slot positions; in a
 * double chest the other three rows are blanked. Every press, wheel and drag inside the parent region that no feature
 * handled earlier (Shulker Access runs before {@link #PHASE}) is consumed here, as is a Shift + click that vanilla would
 * move into the hidden storage, and vanilla's double-click collection is cancelled so it cannot gather from hidden
 * slots. A source box that is moved, removed or replaced ends the view, unless the change is a Shulker Access write
 * the owner explains; the server binds its transactions to the exact source anyway.
 */
public final class ContainerViews {
    /** After Shulker Access's early phase, before Mouse Tweaks, Inventory Sort and vanilla. */
    public static final Identifier PHASE = Identifier.fromNamespaceAndPath("qol_unified", "container_view");
    static final int SLOT = 18;
    private static final int BLANK = 0xFFC6C6C6;
    private static final int PENDING = 0x80FFD24A;

    /** One shown box: the parent screen, the box's menu slot and the exact stack object vanilla synchronized. */
    public record View(AbstractContainerScreen<?> screen, int boxSlot, ItemStack source) {
    }

    private static View view;
    /** Client slot objects hidden by {@link #view}; read by the Mixin on any thread, replaced as a whole. */
    private static volatile Set<Slot> hidden = Set.of();
    private static IntPredicate pending = slot -> false;
    private static BooleanSupplier ownWrite = () -> false;
    private static Runnable readOnly = () -> { };
    private static java.util.function.Predicate<AbstractContainerScreen<?>> presenter = screen -> false;
    private static final Set<Integer> CONSUMED = new HashSet<>();
    private static boolean installed;

    private ContainerViews() {
    }

    // ---- Owners ----

    /** Shulker Access: whether a request concerns a box slot (drawn as pending). */
    public static void pendingProbe(IntPredicate probe) {
        pending = probe;
    }

    /** Shulker Access: whether the last slot changes are its own confirmed or in-flight write on this menu. */
    public static void ownWriteProbe(BooleanSupplier probe) {
        ownWrite = probe;
    }

    /** The owner's localized read-only notice, for an input the view refused. */
    public static void readOnlyNotice(Runnable notice) {
        readOnly = notice;
    }

    /** Inventory Tabs: whether it presents views on this screen now (feature on, its row shown). */
    public static void presenter(java.util.function.Predicate<AbstractContainerScreen<?>> shows) {
        presenter = shows;
    }

    /** Selects the box's view where a presenter shows tabs (quick access, middle-click); false otherwise. */
    public static boolean select(AbstractContainerScreen<?> screen, int boxSlot) {
        return presenter.test(screen) && show(screen, boxSlot);
    }

    /** Installs the tick check and the input guard once. */
    public static void install() {
        if (installed) {
            return;
        }
        installed = true;
        ClientTickEvents.END_CLIENT_TICK.register(mc -> validate());
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (!(screen instanceof ContainerScreen container)) {
                return;
            }
            var click = ScreenMouseEvents.allowMouseClick(screen);
            click.addPhaseOrdering(PHASE, Event.DEFAULT_PHASE);
            click.register(PHASE, (s, event) -> {
                if (active(container) == null) {
                    return true;
                }
                boolean shift = event.hasShiftDown() || mc.hasShiftDown();
                if (covers(container, event.x(), event.y())) {
                    CONSUMED.add(event.button());
                    if (innerAt(container, event.x(), event.y()) >= 0) readOnly.run();
                    return false;
                }
                Slot slot = slotAt(container, event.x(), event.y());
                if (shift && slot != null && slot.container instanceof Inventory && slot.hasItem()) {
                    CONSUMED.add(event.button()); // vanilla would move it into the hidden storage
                    readOnly.run();
                    return false;
                }
                return true;
            });
            ScreenMouseEvents.afterMouseClick(screen).register((s, event, consumed) -> {
                if (active(container) != null) {
                    // Vanilla's double-click collection and Shift + double-click would reach hidden slots.
                    ((ContainerScreenSlotsAccessor) container).qolUnified$setDoubleclick(false);
                }
                return consumed;
            });
            var drag = ScreenMouseEvents.allowMouseDrag(screen);
            drag.addPhaseOrdering(PHASE, Event.DEFAULT_PHASE);
            drag.register(PHASE, (s, event, dx, dy) -> !CONSUMED.contains(event.button()));
            var release = ScreenMouseEvents.allowMouseRelease(screen);
            release.addPhaseOrdering(PHASE, Event.DEFAULT_PHASE);
            release.register(PHASE, (s, event) -> !CONSUMED.remove(event.button()));
            var scroll = ScreenMouseEvents.allowMouseScroll(screen);
            scroll.addPhaseOrdering(PHASE, Event.DEFAULT_PHASE);
            scroll.register(PHASE, (s, x, y, hz, v) -> active(container) == null || !covers(container, x, y));
            var key = ScreenKeyboardEvents.allowKeyPress(screen);
            key.addPhaseOrdering(PHASE, Event.DEFAULT_PHASE);
            key.register(PHASE, (s, event) -> {
                if (event.isEscape() && active(container) != null) {
                    clear(container); // Escape returns to the parent first, like Shulker Access's panel
                    return false;
                }
                return true;
            });
            ScreenEvents.remove(screen).register(s -> {
                CONSUMED.clear();
                clear(container);
            });
        });
    }

    // ---- State ----

    /** Shows the box at {@code boxSlot} in place of the parent's storage; false when it is not an eligible source. */
    public static boolean show(AbstractContainerScreen<?> screen, int boxSlot) {
        if (!eligible(screen, boxSlot)) {
            return false;
        }
        ChestMenu menu = (ChestMenu) screen.getMenu();
        Set<Slot> next = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Slot slot : menu.slots) {
            if (slot.container == menu.getContainer()) next.add(slot);
        }
        view = new View(screen, boxSlot, menu.getSlot(boxSlot).getItem());
        hidden = Collections.unmodifiableSet(next);
        return true;
    }

    /** Returns to the parent's own storage grid. */
    public static void clear(AbstractContainerScreen<?> screen) {
        if (view != null && view.screen() == screen) {
            view = null;
            hidden = Set.of();
        }
    }

    /** The view shown on {@code screen}, or null for the parent's own grid. */
    public static View active(AbstractContainerScreen<?> screen) {
        View v = view;
        return v != null && v.screen() == screen ? v : null;
    }

    /** For SlotHiddenMixin: a client parent slot behind a view. Any thread. */
    public static boolean hidden(Slot slot) {
        Set<Slot> h = hidden;
        return !h.isEmpty() && h.contains(slot);
    }

    /** Whether a slot holds an item the player has, hidden or not: Inventory Search keeps one stable parent total. */
    public static boolean counted(Slot slot) {
        return slot.isActive() || hidden(slot);
    }

    /**
     * A box directly in the parent's own storage, of a single, double, trapped chest, barrel or Ender Chest screen
     * (vanilla's exact ContainerScreen with a 3- or 6-row chest menu).
     */
    public static boolean eligible(AbstractContainerScreen<?> screen, int slot) {
        if (screen.getClass() != ContainerScreen.class || !(screen.getMenu() instanceof ChestMenu menu)
                || menu.getRowCount() != 3 && menu.getRowCount() != 6 || slot < 0
                || slot >= menu.getRowCount() * 9 || menu.getSlot(slot).container != menu.getContainer()) {
            return false;
        }
        return box(menu.getSlot(slot).getItem());
    }

    /** A Shulker Box item that holds no loot table and is a single item. */
    public static boolean box(ItemStack stack) {
        return ClientItemContents.isShulkerBox(stack) && stack.getCount() == 1
                && !stack.has(DataComponents.CONTAINER_LOOT);
    }

    /** Ends a view whose source changed in a way no own write explains, and rebinds after an own write. */
    static void validate() {
        View v = view;
        if (v == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        var menu = v.screen().getMenu();
        if (mc.gui.screen() != v.screen() || mc.player == null || mc.player.containerMenu != menu) {
            view = null;
            hidden = Set.of();
            return;
        }
        ItemStack now = menu.getSlot(v.boxSlot()).getItem();
        if (now == v.source()) {
            return;
        }
        if (box(now) && ownWrite.getAsBoolean()) {
            view = new View(v.screen(), v.boxSlot(), now); // synchronized after this player's own write
        } else {
            clear(v.screen()); // moved, removed or replaced: never retarget, return to the parent
        }
    }

    // ---- Geometry (screen coordinates) ----

    private static List<Slot> parentSlots(AbstractContainerScreen<?> screen) {
        ChestMenu menu = (ChestMenu) screen.getMenu();
        return menu.slots.subList(0, menu.getRowCount() * 9);
    }

    /** Whether the point is inside the parent's storage region (every hidden slot, gaps included). */
    public static boolean covers(AbstractContainerScreen<?> screen, double x, double y) {
        if (active(screen) == null) {
            return false;
        }
        var acc = (ContainerScreenLayoutAccessor) screen;
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        for (Slot s : parentSlots(screen)) {
            minX = Math.min(minX, s.x - 1);
            minY = Math.min(minY, s.y - 1);
            maxX = Math.max(maxX, s.x + SLOT - 1);
            maxY = Math.max(maxY, s.y + SLOT - 1);
        }
        double rx = x - acc.qolUnified$layoutLeft();
        double ry = y - acc.qolUnified$layoutTop();
        return rx >= minX && rx < maxX && ry >= minY && ry < maxY;
    }

    /** The box cell (0–26) under the point, or -1. */
    public static int innerAt(AbstractContainerScreen<?> screen, double x, double y) {
        if (active(screen) == null) {
            return -1;
        }
        var acc = (ContainerScreenLayoutAccessor) screen;
        int rx = (int) Math.floor(x) - acc.qolUnified$layoutLeft();
        int ry = (int) Math.floor(y) - acc.qolUnified$layoutTop();
        List<Slot> slots = parentSlots(screen);
        for (int i = 0; i < 27; i++) {
            Slot s = slots.get(i);
            if (rx >= s.x - 1 && rx < s.x + SLOT - 1 && ry >= s.y - 1 && ry < s.y + SLOT - 1) {
                return i;
            }
        }
        return -1;
    }

    private static Slot slotAt(AbstractContainerScreen<?> screen, double x, double y) {
        return unified.qol.core.era.SlotLookup.at((ContainerScreenSlotsAccessor) screen, x, y);
    }

    /** The 27 cells of a box's container component. */
    public static NonNullList<ItemStack> contents(ItemStack box) {
        NonNullList<ItemStack> list = NonNullList.withSize(27, ItemStack.EMPTY);
        box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(list);
        return list;
    }

    // ---- Drawing ----

    /**
     * From ContainerScreenEraMixin at the end of vanilla's slots, in the container's translated pose: the box's cells,
     * Inventory Search's marks for them, the hover highlight and the hovered item's tooltip.
     */
    public static void draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mouseX, int mouseY) {
        View v = active(screen);
        if (v == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        List<Slot> slots = parentSlots(screen);
        for (int i = 27; i < slots.size(); i++) {
            Slot s = slots.get(i);
            g.fill(s.x - 1, s.y - 1, s.x + SLOT - 1, s.y + SLOT - 1, BLANK);
        }
        ItemStack box = screen.getMenu().getSlot(v.boxSlot()).getItem();
        NonNullList<ItemStack> items = contents(box);
        ContainerSearch.View search = ContainerSearch.of(box);
        int hovered = innerAt(screen, mouseX, mouseY);
        int ordinal = 0;
        for (int i = 0; i < 27; i++) {
            Slot s = slots.get(i);
            ItemStack item = items.get(i);
            if (!item.isEmpty()) {
                g.item(item, s.x, s.y);
                if (search != null) search.draw(g, mc.font, ordinal++, s.x, s.y);
                g.itemDecorations(mc.font, item, s.x, s.y);
            }
            if (i == hovered) {
                g.fill(s.x, s.y, s.x + 16, s.y + 16, 0x80FFFFFF);
            }
        }
        if (pending.test(v.boxSlot())) {
            Slot first = slots.get(0);
            Slot last = slots.get(26);
            g.fill(first.x, first.y, last.x + 16, last.y + 16, PENDING);
        }
        if (hovered >= 0 && !items.get(hovered).isEmpty() && screen.getMenu().getCarried().isEmpty()) {
            g.setTooltipForNextFrame(mc.font, items.get(hovered), mouseX, mouseY);
        }
    }
}
