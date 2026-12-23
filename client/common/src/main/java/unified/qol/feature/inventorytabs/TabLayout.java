package unified.qol.feature.inventorytabs;

import org.jspecify.annotations.Nullable;
import unified.qol.core.gui.GuiAlign;
import unified.qol.core.gui.GuiAllocation;
import unified.qol.core.gui.GuiContribution;
import unified.qol.core.gui.GuiRect;
import unified.qol.core.gui.GuiSlotState;
import unified.qol.core.gui.InventoryLayoutCoordinator;

/**
 * Where the tabs go on a container screen (inventory-tabs-v1.md §21.1, §22; modular-inventory-gui-v1.md §18, MG3). The
 * row itself comes from the shared {@link InventoryLayoutCoordinator} snapshot: Inventory Tabs contributes
 * {@link #contribution} (order 100, above Inventory Search's 200) and only does the slot arithmetic and paging inside
 * the rectangle it receives ({@link #inRow}). Tabs are {@link #TAB} px wide and {@link #TAB} px tall, or
 * {@link #COMPACT} px tall when the coordinator compacts the row; a collapsed row hides the tabs rather than overlap
 * anything. The container, its slots and other widgets never move. Pure geometry in GUI pixels, unit-tested.
 */
public final class TabLayout {
    public static final String ID = "qol.inventory_tabs";
    public static final int TAB = 22;
    /** The compact tab height: an item icon and its frame (§8.1). */
    public static final int COMPACT = 18;
    public static final int GAP = 2;
    public static final int STEP = TAB + GAP;
    /** Fewer slots than this is not a usable tab bar. */
    public static final int MIN_CAPACITY = 2;
    /** A paged row needs Previous, at least one tab and Next. */
    public static final int MIN_PAGED = 3;
    /** Above Inventory Search (200); keeps space before Search when both do not fit (Q-GUI2, recommended). */
    public static final int ORDER = 100;
    public static final int PRIORITY = 20;

    /** Above the container (the shared row), in a column on its left (no room above, SA3.2), or hidden. */
    public enum Side { ABOVE, LEFT, HIDDEN }

    /**
     * @param capacity how many slots fit in the row; with more tabs, two of them are Previous and Next
     * @param height the tabs' height: {@link #TAB}, or {@link #COMPACT} in a compact row
     */
    public record Placement(Side side, int x, int y, int capacity, int height) {
        public int slotX(int i) {
            return side == Side.LEFT ? x : x + i * STEP;
        }

        public int slotY(int i) {
            return side == Side.LEFT ? y + i * STEP : y;
        }
    }

    public static final Placement HIDDEN_PLACEMENT = new Placement(Side.HIDDEN, 0, 0, 0, 0);

    private TabLayout() {
    }

    /** The width {@code slots} tab slots need. */
    public static int width(int slots) {
        return slots * STEP - GAP;
    }

    /**
     * Inventory Tabs' contribution for a container {@code imageWidth} wide with {@code boxes} Shulker Box tabs after the
     * pinned parent tab (SA3.1). Not {@code visible} (feature off, gate off, no box): no space is reserved. The row wants
     * the container's width and needs the parent and one box, or the parent, Previous, a box and Next.
     */
    public static GuiContribution contribution(int imageWidth, int boxes, boolean visible) {
        int min = width(Math.min(boxes + 1, 1 + MIN_PAGED));
        return new GuiContribution(ID, ORDER, PRIORITY, TAB, COMPACT, Math.max(min, imageWidth), min, GuiAlign.START,
                visible);
    }

    /**
     * The tabs inside the coordinator's {@code allocation} (null or without a rectangle: hidden), for the pinned parent
     * and {@code boxes} box tabs. Slot 0 is the parent; the box tabs page in the remaining {@code capacity - 1} slots.
     */
    public static Placement inRow(@Nullable GuiAllocation allocation, int boxes) {
        int count = boxes + 1;
        GuiRect r = allocation == null ? null : allocation.rect();
        if (r == null) {
            return HIDDEN_PLACEMENT;
        }
        int capacity = Math.max(0, (r.width() + GAP) / STEP);
        boolean usable = count <= capacity ? capacity >= MIN_CAPACITY : capacity >= 1 + MIN_PAGED;
        int height = allocation.state() == GuiSlotState.COMPACT ? COMPACT : TAB;
        return usable ? new Placement(Side.ABOVE, r.x(), r.y(), capacity, height) : HIDDEN_PLACEMENT;
    }

    /**
     * The column beside a container whose band above has no room for the row (SA3.2: a double chest at GUI scale 3 in
     * a 1280 × 720 window): left of the container from its top, as many tabs as its height holds, with the same
     * parent-first and paging rules. Hidden when the screen has no room on the left either.
     */
    public static Placement beside(int containerLeft, int containerTop, int containerHeight, int boxes) {
        int x = containerLeft - GAP - TAB;
        int capacity = Math.max(0, (containerHeight + GAP) / STEP);
        int count = boxes + 1;
        boolean usable = x >= 0 && containerTop >= 0
                && (count <= capacity ? capacity >= MIN_CAPACITY : capacity >= 1 + MIN_PAGED);
        return usable ? new Placement(Side.LEFT, x, containerTop, capacity, TAB) : HIDDEN_PLACEMENT;
    }

    /** Whether {@code count} tabs need Previous and Next in a row of {@code capacity} slots. */
    public static boolean paged(int count, int capacity) {
        return count > capacity;
    }

    /** Tabs shown on one page: every slot, or all but Previous and Next. */
    public static int perPage(int count, int capacity) {
        return count <= capacity ? capacity : Math.max(1, capacity - 2);
    }

    /** The number of pages for {@code count} tabs; the last page may hold fewer. */
    public static int pages(int count, int capacity) {
        if (capacity <= 0) {
            return 1;
        }
        int per = perPage(count, capacity);
        return Math.max(1, (count + per - 1) / per);
    }

    /**
     * The page after the row's capacity changed (resize, GUI scale, a row appearing or leaving): the page holding the
     * first tab shown before, so the view does not jump to the first page; then moved to the page holding
     * {@code activeIndex} if that tab would be off-page.
     */
    public static int repage(int activeIndex, int page, int oldCapacity, int newCapacity, int count) {
        if (page < 0 || oldCapacity <= 0) {
            return pageFor(activeIndex, page, count, newCapacity);
        }
        int first = page * perPage(count, oldCapacity);
        int anchored = Math.min(first / perPage(count, newCapacity), pages(count, newCapacity) - 1);
        return pageFor(activeIndex, anchored, count, newCapacity);
    }

    /**
     * The page to show: {@code remembered} when it is valid and shows {@code activeIndex} (or nothing is active), else
     * the page holding {@code activeIndex}, else the first.
     */
    public static int pageFor(int activeIndex, int remembered, int count, int capacity) {
        int pages = pages(count, capacity);
        int per = perPage(count, capacity);
        int activePage = activeIndex >= 0 ? Math.min(activeIndex / per, pages - 1) : -1;
        if (remembered >= 0 && remembered < pages && (activePage < 0 || activePage == remembered)) {
            return remembered;
        }
        return Math.max(0, activePage);
    }
}
