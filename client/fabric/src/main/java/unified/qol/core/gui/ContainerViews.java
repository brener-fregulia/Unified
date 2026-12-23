package unified.qol.core.gui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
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
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.client.era.ClientEra;
import unified.qol.core.era.SlotLookup;
import unified.qol.core.item.ClientItemContents;
import unified.qol.core.item.ContainerSearch;
import unified.qol.mixin.ChestScreenRowsAccessor;
import unified.qol.mixin.ContainerScreenLayoutAccessor;
import unified.qol.mixin.ContainerScreenSlotsAccessor;
import unified.qol.mixin.ContainerViewGeometryAccessor;
import unified.qol.mixin.ScreenTitleAccessor;
import unified.qol.mixin.SlotPositionAccessor;

/**
 * A Shulker Box shown in place of its parent's storage grid (inventory-tabs-v1.md §SA3.1, §SA3.2). Client presentation
 * only: the parent menu stays the open, authoritative menu, nothing is predicted and no slot content is written here.
 *
 * <p><b>One presentation state.</b> {@link #view} is the only selection: the selected tab, the cells drawn, the hidden
 * slots, the layout and every input decision derive from it, so they cannot disagree.
 *
 * <p><b>Hidden parent slots (SA3.2, defense in depth).</b> While a view is shown, the parent's storage slots
 * <ol>
 *   <li>report {@link Slot#isActive()} false ({@code SlotHiddenMixin}), so vanilla neither draws, hovers nor clicks
 *       them in either slot era;</li>
 *   <li>move out of every screen ({@code SlotPositionAccessor}), so no geometric hit test, vanilla's or another mod's
 *       (inventory mods that walk {@code menu.slots} and test positions), finds them under the box's cells;</li>
 *   <li>are refused at {@code MultiPlayerGameMode.handleContainerInput} ({@link #allowInput}): a click that addresses a
 *       hidden slot, or a quick move or collect-all that would move items into or out of the hidden storage, is dropped
 *       before vanilla predicts or sends it, whoever asked;</li>
 *   <li>and a raw container click packet addressing them is not sent ({@link #allowPacket}).</li>
 * </ol>
 * Inventory Search keeps counting them through {@link #counted}.
 *
 * <p><b>Compact layout (SA3.2).</b> The 27 cells use the parent's first three rows. A double chest is drawn with
 * vanilla's own background at three rows and its player inventory moves up three rows; the container's top stays where
 * the parent's was, so the tabs never move. Restored exactly when the view ends or the screen closes.
 *
 * <p>A source box that is removed, moved away or replaced by a different box ends the view. A change of the box's
 * contents keeps it (this player's write, its resynchronization, or someone else's edit of the same box); the owner is
 * told when the change was not its own, so it never reuses an authorization across it. Vanilla sends nothing for an
 * identical replacement, so the view cannot see one; the server binds every transaction to its exact source.
 */
public final class ContainerViews {
    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified/inventory_tabs");
    /** After Shulker Access's early phase, before Mouse Tweaks, Inventory Sort and vanilla. */
    public static final Identifier PHASE = Identifier.fromNamespaceAndPath("qol_unified", "container_view");
    static final int SLOT = 18;
    /** Hidden slots move here: outside any screen at any GUI scale. */
    private static final int AWAY = -100_000;
    private static final int ROWS = 3;
    private static final int LOCK = 9;
    private static final long PENDING_SHOWN_AFTER_NANOS = 300_000_000L;
    private static final long NOTICE_NANOS = 1_500_000_000L;

    /** Whether the owner may change the shown box, and why not. */
    public enum Access {
        WRITABLE,
        /** The server does not grant Shulker Access here (vanilla, Paper before SA4, policy off, no permission). */
        READ_ONLY_SERVER,
        /** The server refused this parent's storage (unqualified, for example Lithium's hopper storage). */
        READ_ONLY_STORAGE,
        /** Shulker Access is off in this client. */
        READ_ONLY_OFF,
    }

    /**
     * Whether interactive Shulker Access is available on a parent now (SA3.3): Inventory Tabs is its presentation, so
     * it shows tabs only when this is {@link #AVAILABLE}. {@link #PENDING} is the short wait for the server's first
     * answer on a newly opened parent; once available, only an explicit, lasting refusal or revocation ends it.
     */
    public enum Availability {
        AVAILABLE, PENDING, UNAVAILABLE
    }

    /** The owner's availability answer for a parent; {@code probe} is a box it may ask the server about. */
    @FunctionalInterface
    public interface AvailabilityProbe {
        Availability of(AbstractContainerScreen<?> screen, int probe);
    }

    /** What the lock and the short notices say. */
    public enum Notice {
        READ_ONLY_SERVER, READ_ONLY_STORAGE, READ_ONLY_OFF, BLOCKED
    }

    /** One shown box: the parent screen, the box's menu slot and the exact stack object vanilla synchronized. */
    public record View(AbstractContainerScreen<?> screen, int boxSlot, ItemStack source) {
    }

    /** A screen's own geometry before a view changed it, restored exactly. */
    private record Geometry(AbstractContainerScreen<?> screen, int imageHeight, int labelY, int rows,
            Map<Slot, int[]> positions, int[][] cells, Component title) {
    }

    private static View view;
    private static Geometry geometry;
    /** Client slot objects hidden by {@link #view}; read by the Mixin on any thread, replaced as a whole. */
    private static volatile Set<Slot> hidden = Set.of();
    private static IntPredicate pending = slot -> false;
    private static IntConsumer sourceChanged = slot -> { };
    private static IntFunction<Access> access = slot -> Access.READ_ONLY_OFF;
    private static AvailabilityProbe availability = (screen, probe) -> Availability.UNAVAILABLE;
    private static IntPredicate interactive = slot -> false;
    private static boolean withoutAccessForDevelopment;
    private static Function<Notice, Component> texts = notice -> Component.empty();
    private static Predicate<AbstractContainerScreen<?>> presenter = screen -> false;
    private static final Set<Integer> CONSUMED = new HashSet<>();
    private static boolean installed;
    private static long pendingSince = -1;
    private static Notice notice;
    private static long noticeAt;
    private static long blockedInputs;
    private static long blockedPackets;
    private static final List<String> SENT = new ArrayList<>();

    private ContainerViews() {
    }

    // ---- Owners ----

    /** Shulker Access: whether a request concerns a box slot (shown as pending when it takes long). */
    public static void pendingProbe(IntPredicate probe) {
        pending = probe;
    }

    /** Shulker Access: the shown box's contents changed; the owner decides whether the change was its own. */
    public static void sourceChangedProbe(IntConsumer probe) {
        sourceChanged = probe;
    }

    /** Shulker Access: whether the box at a parent slot can be changed now. */
    public static void accessProbe(IntFunction<Access> probe) {
        access = probe;
    }

    /**
     * Shulker Access: whether interactive access is available on a parent, and whether the server accepts a box as a
     * source (a box it refused is never offered as a tab).
     */
    public static void availabilityProbe(AvailabilityProbe probe, IntPredicate acceptedBox) {
        availability = probe;
        interactive = acceptedBox;
    }

    /** Interactive access on this parent now, asking the server about {@code probe} while unknown. */
    public static Availability availability(AbstractContainerScreen<?> screen, int probe) {
        return withoutAccessForDevelopment ? Availability.AVAILABLE : availability.of(screen, probe);
    }

    /** An eligible box that interactive access may address: offered as a tab. */
    public static boolean interactive(AbstractContainerScreen<?> screen, int slot) {
        return eligible(screen, slot) && (withoutAccessForDevelopment || interactive.test(slot));
    }

    /** Inventory Tabs: the localized lock and notice texts. */
    public static void texts(Function<Notice, Component> localized) {
        texts = localized;
    }

    /** Inventory Tabs: whether it presents views on this screen now (feature on, its row shown). */
    public static void presenter(Predicate<AbstractContainerScreen<?>> shows) {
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
            if (active(container) != null) {
                apply(container); // init centred the compact image and rebuilt 26.4's slot widgets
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
                    if (innerAt(container, event.x(), event.y()) >= 0) refused(container);
                    return false;
                }
                Slot slot = slotAt(container, event.x(), event.y());
                if (shift && slot != null && slot.container instanceof Inventory && slot.hasItem()) {
                    CONSUMED.add(event.button()); // vanilla would move it into the hidden storage
                    refused(container);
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
                    clear(container); // Escape returns to the parent first [Approved 2026-12-17, PO, SA3.2]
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
        if (geometry != null && geometry.screen() != screen) {
            restore();
        }
        if (geometry == null) {
            geometry = capture((ContainerScreen) screen);
        }
        Set<Slot> next = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Slot slot : menu.slots) {
            if (slot.container == menu.getContainer()) next.add(slot);
        }
        view = new View(screen, boxSlot, menu.getSlot(boxSlot).getItem());
        hidden = Collections.unmodifiableSet(next);
        pendingSince = -1;
        notice = null;
        boolean resized = ((ChestScreenRowsAccessor) screen).qolUnified$rows() != ROWS;
        apply((ContainerScreen) screen);
        if (resized) relayout(screen);
        return true;
    }

    /** Returns to the parent's own storage grid and layout. */
    public static void clear(AbstractContainerScreen<?> screen) {
        if (view != null && view.screen() == screen) {
            view = null;
            hidden = Set.of();
            notice = null;
        }
        if (geometry != null && geometry.screen() == screen) {
            boolean resized = geometry.rows() != ROWS;
            restore();
            if (resized) relayout(screen);
        }
    }

    /**
     * After the image changed height (a double chest's 54 and 27 cells), lays the screen out again exactly as a window
     * resize does: vanilla centres the image and draws its background there, and every widget (tabs, search, sort
     * controls) is placed around the new image. Queued to the start of the next frame, before it is drawn, so it never
     * clears the widget list while a tab's own click is being dispatched.
     */
    private static void relayout(AbstractContainerScreen<?> screen) {
        Minecraft mc = Minecraft.getInstance();
        mc.schedule(() -> {
            if (ClientEra.screen(mc) == screen) {
                screen.init(screen.width, screen.height);
            }
        });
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

    /** The same box seen again: the same item and every component but its contents. */
    static boolean sameBox(ItemStack before, ItemStack now) {
        return box(now) && ItemStack.isSameItem(before, now)
                && before.getComponentsPatch().forget(t -> t == DataComponents.CONTAINER)
                        .equals(now.getComponentsPatch().forget(t -> t == DataComponents.CONTAINER));
    }

    /** Ends a view whose source is gone or another box; follows a change of the same box's contents. */
    static void validate() {
        View v = view;
        if (v == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        var menu = v.screen().getMenu();
        if (ClientEra.screen(mc) != v.screen() || mc.player == null || mc.player.containerMenu != menu) {
            clear(v.screen());
            return;
        }
        ItemStack now = menu.getSlot(v.boxSlot()).getItem();
        if (now == v.source()) {
            return;
        }
        if (sameBox(v.source(), now)) {
            view = new View(v.screen(), v.boxSlot(), now);
            sourceChanged.accept(v.boxSlot());
        } else {
            clear(v.screen()); // removed, moved away or another box: never retarget, return to the parent
        }
    }

    // ---- Input safety ----

    /**
     * From {@code MultiPlayerGameMode.handleContainerInput}, before vanilla predicts or sends a click: false drops a
     * click that would reach the hidden parent storage while a view is shown.
     */
    public static boolean allowInput(int containerId, int slot, ContainerInput input) {
        View v = view;
        if (v == null || v.screen().getMenu().containerId != containerId) {
            return true;
        }
        var menu = v.screen().getMenu();
        boolean hiddenSlot = slot >= 0 && slot < menu.slots.size() && hidden(menu.getSlot(slot));
        if (!hiddenSlot && input != ContainerInput.QUICK_MOVE && input != ContainerInput.PICKUP_ALL) {
            return true;
        }
        blockedInputs++;
        LOGGER.debug("[inventory_tabs] dropped {} on slot {} while a Shulker Box view is shown", input, slot);
        refused(v.screen());
        return false;
    }

    /** The last line, for a raw container click packet: never send one that addresses a hidden slot. */
    public static boolean allowPacket(ServerboundContainerClickPacket click) {
        View v = view;
        if (v == null || v.screen().getMenu().containerId != click.containerId()) {
            return true;
        }
        var menu = v.screen().getMenu();
        boolean reaches = click.containerInput() == ContainerInput.QUICK_MOVE
                || click.containerInput() == ContainerInput.PICKUP_ALL || hiddenIndex(menu, click.slotNum());
        for (int changed : click.changedSlots().keySet()) {
            reaches |= hiddenIndex(menu, changed);
        }
        if (SENT.size() >= 512) SENT.removeFirst();
        SENT.add(click.containerInput() + " " + click.slotNum() + " " + click.changedSlots().keySet()
                + (reaches ? " BLOCKED" : ""));
        if (!reaches) {
            return true;
        }
        blockedPackets++;
        LOGGER.warn("[inventory_tabs] a container click packet for hidden slot {} ({}) was not sent: it bypassed the "
                + "client's click handling", click.slotNum(), click.containerInput());
        return false;
    }

    private static boolean hiddenIndex(net.minecraft.world.inventory.AbstractContainerMenu menu, int index) {
        return index >= 0 && index < menu.slots.size() && hidden(menu.getSlot(index));
    }

    /** An input the view refused: the reason, briefly, next to the lock. */
    public static void refused(AbstractContainerScreen<?> screen) {
        View v = active(screen);
        if (v == null) {
            return;
        }
        notice = switch (access.apply(v.boxSlot())) {
            case WRITABLE -> Notice.BLOCKED;
            case READ_ONLY_SERVER -> Notice.READ_ONLY_SERVER;
            case READ_ONLY_STORAGE -> Notice.READ_ONLY_STORAGE;
            case READ_ONLY_OFF -> Notice.READ_ONLY_OFF;
        };
        noticeAt = System.nanoTime();
    }

    // ---- Geometry ----

    private static Geometry capture(ContainerScreen screen) {
        var acc = (ContainerViewGeometryAccessor) screen;
        ChestMenu menu = screen.getMenu();
        Map<Slot, int[]> positions = new IdentityHashMap<>();
        for (Slot slot : menu.slots) {
            positions.put(slot, new int[] {slot.x, slot.y});
        }
        int[][] cells = new int[27][];
        for (int i = 0; i < 27; i++) {
            Slot s = menu.getSlot(i);
            cells[i] = new int[] {s.x, s.y};
        }
        return new Geometry(screen, acc.qolUnified$viewImageHeight(), acc.qolUnified$viewInventoryLabelY(),
                ((ChestScreenRowsAccessor) screen).qolUnified$rows(), positions, cells, screen.getTitle());
    }

    /** The compact view layout: hidden slots away, the player's slots up, 3 rows drawn, the top kept. */
    private static void apply(ContainerScreen screen) {
        Geometry g = geometry;
        if (g == null || g.screen() != screen) {
            return;
        }
        ChestMenu menu = screen.getMenu();
        int delta = (g.rows() - ROWS) * SLOT;
        for (Slot slot : menu.slots) {
            int[] at = g.positions().get(slot);
            if (at == null) continue;
            boolean parent = slot.container == menu.getContainer();
            move(slot, parent ? AWAY : at[0], parent ? AWAY : at[1] - delta);
        }
        var acc = (ContainerViewGeometryAccessor) screen;
        ((ChestScreenRowsAccessor) screen).qolUnified$setRows(ROWS);
        acc.qolUnified$setViewImageHeight(g.imageHeight() - delta);
        acc.qolUnified$setViewInventoryLabelY(g.labelY() - delta);
        // Where vanilla centres (and draws) an image of this height; init() computes the same after relayout().
        acc.qolUnified$setViewTop((screen.height - (g.imageHeight() - delta)) / 2);
        View v = active(screen);
        if (v != null) ((ScreenTitleAccessor) screen).qolUnified$setTitle(title(v.source()));
        SlotLookup.relayout((ContainerScreenSlotsAccessor) screen);
    }

    /**
     * The title of a shown box (SA3.3): its custom name, formatting included, else vanilla's own Shulker Box screen
     * title, exactly as vanilla titles that box when it is placed and opened. A resource pack that styles or hides
     * that title (container art with the title drawn in) therefore keeps its presentation.
     */
    public static Component title(ItemStack box) {
        Component custom = box.get(DataComponents.CUSTOM_NAME);
        return custom != null ? custom : Component.translatable("container.shulkerBox");
    }

    /** The parent's own title, also while a box is shown; null without a view. */
    public static Component parentTitle(AbstractContainerScreen<?> screen) {
        Geometry g = geometry;
        return g != null && g.screen() == screen ? g.title() : null;
    }

    /** Puts every value back exactly as vanilla computed it. */
    private static void restore() {
        Geometry g = geometry;
        geometry = null;
        if (g == null) {
            return;
        }
        ContainerScreen screen = (ContainerScreen) g.screen();
        for (var e : g.positions().entrySet()) {
            move(e.getKey(), e.getValue()[0], e.getValue()[1]);
        }
        var acc = (ContainerViewGeometryAccessor) screen;
        ((ChestScreenRowsAccessor) screen).qolUnified$setRows(g.rows());
        acc.qolUnified$setViewImageHeight(g.imageHeight());
        acc.qolUnified$setViewInventoryLabelY(g.labelY());
        acc.qolUnified$setViewTop((screen.height - g.imageHeight()) / 2);
        ((ScreenTitleAccessor) screen).qolUnified$setTitle(g.title());
        SlotLookup.relayout((ContainerScreenSlotsAccessor) screen);
    }

    private static void move(Slot slot, int x, int y) {
        var position = (SlotPositionAccessor) slot;
        position.qolUnified$setX(x);
        position.qolUnified$setY(y);
    }

    /** A cell's top-left inside the container (the parent's first 27 slot positions). */
    private static int[] cell(int i) {
        return geometry.cells()[i];
    }

    /** Whether the point is inside the box's 27 cells (gaps included). */
    public static boolean covers(AbstractContainerScreen<?> screen, double x, double y) {
        if (active(screen) == null || geometry == null || geometry.screen() != screen) {
            return false;
        }
        var acc = (ContainerScreenLayoutAccessor) screen;
        int[] first = cell(0);
        int[] last = cell(26);
        double rx = x - acc.qolUnified$layoutLeft();
        double ry = y - acc.qolUnified$layoutTop();
        return rx >= first[0] - 1 && rx < last[0] + SLOT - 1 && ry >= first[1] - 1 && ry < last[1] + SLOT - 1;
    }

    /** The box cell (0–26) under the point, or -1. */
    public static int innerAt(AbstractContainerScreen<?> screen, double x, double y) {
        if (active(screen) == null || geometry == null || geometry.screen() != screen) {
            return -1;
        }
        var acc = (ContainerScreenLayoutAccessor) screen;
        int rx = (int) Math.floor(x) - acc.qolUnified$layoutLeft();
        int ry = (int) Math.floor(y) - acc.qolUnified$layoutTop();
        for (int i = 0; i < 27; i++) {
            int[] c = cell(i);
            if (rx >= c[0] - 1 && rx < c[0] + SLOT - 1 && ry >= c[1] - 1 && ry < c[1] + SLOT - 1) {
                return i;
            }
        }
        return -1;
    }

    /** The screen position of a cell's centre, or null without a view; development tests aim with it. */
    public static int[] cellCenter(AbstractContainerScreen<?> screen, int cell) {
        if (active(screen) == null || geometry == null) {
            return null;
        }
        var acc = (ContainerScreenLayoutAccessor) screen;
        int[] c = cell(cell);
        return new int[] {acc.qolUnified$layoutLeft() + c[0] + 8, acc.qolUnified$layoutTop() + c[1] + 8};
    }

    /** The lock's rectangle in screen coordinates: the title row's right end. */
    private static int[] lockAt(AbstractContainerScreen<?> screen) {
        var acc = (ContainerScreenLayoutAccessor) screen;
        return new int[] {acc.qolUnified$layoutLeft() + acc.qolUnified$layoutImageWidth() - 8 - LOCK,
                acc.qolUnified$layoutTop() + 4};
    }

    private static Slot slotAt(AbstractContainerScreen<?> screen, double x, double y) {
        return SlotLookup.at((ContainerScreenSlotsAccessor) screen, x, y);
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
     * Inventory Search's marks for them, the hover highlight, the hovered item's tooltip, and the lock of a read-only
     * box with its reason on hover or right after a refused input.
     */
    public static void draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mouseX, int mouseY) {
        View v = active(screen);
        if (v == null || geometry == null || geometry.screen() != screen) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ItemStack box = screen.getMenu().getSlot(v.boxSlot()).getItem();
        NonNullList<ItemStack> items = contents(box);
        ContainerSearch.View search = ContainerSearch.of(box);
        int hovered = innerAt(screen, mouseX, mouseY);
        int ordinal = 0;
        for (int i = 0; i < 27; i++) {
            int[] c = cell(i);
            ItemStack item = items.get(i);
            if (!item.isEmpty()) {
                g.item(item, c[0], c[1]);
                if (search != null) search.draw(g, mc.font, ordinal++, c[0], c[1]);
                g.itemDecorations(mc.font, item, c[0], c[1]);
            }
            if (i == hovered) {
                g.fill(c[0], c[1], c[0] + 16, c[1] + 16, 0x80FFFFFF);
            }
        }
        long now = System.nanoTime();
        if (pending.test(v.boxSlot())) {
            if (pendingSince < 0) pendingSince = now;
            if (now - pendingSince > PENDING_SHOWN_AFTER_NANOS) {
                // Only a slow answer is shown, never the parent: the cells stay and dim slightly.
                int[] first = cell(0);
                int[] last = cell(26);
                g.fill(first[0], first[1], last[0] + 16, last[1] + 16, 0x30000000);
            }
        } else {
            pendingSince = -1;
        }
        Access state = access.apply(v.boxSlot());
        var acc = (ContainerScreenLayoutAccessor) screen;
        int[] lock = lockAt(screen);
        int lx = lock[0] - acc.qolUnified$layoutLeft();
        int ly = lock[1] - acc.qolUnified$layoutTop();
        boolean flashing = notice != null && now - noticeAt < NOTICE_NANOS;
        if (state != Access.WRITABLE) {
            drawLock(g, lx, ly, flashing);
        }
        boolean overLock = mouseX >= lock[0] && mouseX < lock[0] + LOCK && mouseY >= lock[1] && mouseY < lock[1] + LOCK;
        if (flashing) {
            g.setTooltipForNextFrame(mc.font, texts.apply(notice), lock[0], lock[1] + LOCK + 12);
        } else if (overLock && state != Access.WRITABLE) {
            g.setTooltipForNextFrame(mc.font, texts.apply(switch (state) {
                case READ_ONLY_STORAGE -> Notice.READ_ONLY_STORAGE;
                case READ_ONLY_OFF -> Notice.READ_ONLY_OFF;
                default -> Notice.READ_ONLY_SERVER;
            }), mouseX, mouseY);
        } else if (hovered >= 0 && !items.get(hovered).isEmpty() && screen.getMenu().getCarried().isEmpty()) {
            g.setTooltipForNextFrame(mc.font, items.get(hovered), mouseX, mouseY);
        }
    }

    /** A small padlock drawn with fills (no texture): grey, red while a refusal is being explained. */
    private static void drawLock(GuiGraphicsExtractor g, int x, int y, boolean flashing) {
        int body = flashing ? 0xFFB02E26 : 0xFF6B6B6B;
        int edge = 0xFF3F3F3F;
        g.fill(x + 2, y, x + 7, y + 1, edge); // shackle
        g.fill(x + 2, y, x + 3, y + 4, edge);
        g.fill(x + 6, y, x + 7, y + 4, edge);
        g.fill(x, y + 4, x + LOCK, y + LOCK, edge); // body
        g.fill(x + 1, y + 5, x + LOCK - 1, y + LOCK - 1, body);
        g.fill(x + 4, y + 6, x + 5, y + 7, 0xFFFFFFFF); // keyhole
    }

    // ---- Development and diagnostics ----

    /** Clicks dropped before prediction while a view was shown. */
    public static long blockedInputsForDevelopment() {
        return blockedInputs;
    }

    /** Raw container click packets refused while a view was shown (each also logged as a warning). */
    public static long blockedPacketsForDevelopment() {
        return blockedPackets;
    }

    /** Container click packets sent (or refused) while a view was shown: "input slot [changed slots]". */
    public static List<String> sentClicksForDevelopment() {
        return List.copyOf(SENT);
    }

    public static void resetForDevelopment() {
        SENT.clear();
        blockedInputs = 0;
        blockedPackets = 0;
    }

    /**
     * Development game tests only (never called by production code): present views without interactive access, so
     * the read-only fallbacks that production keeps behind the availability policy (the lock, the input and packet
     * guards) stay tested.
     */
    public static void presentWithoutAccessForDevelopment(boolean value) {
        withoutAccessForDevelopment = value;
    }

    /** The notice shown now, or null. */
    public static Notice noticeForDevelopment() {
        return notice != null && System.nanoTime() - noticeAt < NOTICE_NANOS ? notice : null;
    }
}
