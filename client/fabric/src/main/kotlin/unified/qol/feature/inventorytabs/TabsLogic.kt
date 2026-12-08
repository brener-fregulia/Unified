package unified.qol.feature.inventorytabs

import net.minecraft.core.BlockPos
import unified.qol.core.gui.GuiAlign
import unified.qol.core.gui.GuiAllocation
import unified.qol.core.gui.GuiContribution
import unified.qol.core.gui.GuiSlotState
import unified.qol.core.gui.InventoryLayoutCoordinator

/**
 * Where the tabs go on a container screen (inventory-tabs-v1.md §21.1, §22; modular-inventory-gui-v1.md §18, MG3).
 * The row itself comes from the shared [InventoryLayoutCoordinator] snapshot: Inventory Tabs contributes [contribution]
 * (order 100, above Inventory Search's 200) and only does the slot arithmetic and paging inside the rectangle it
 * receives ([inRow]). Tabs are [TAB] px wide and [TAB] px tall, or [COMPACT] px tall when the
 * coordinator compacts the row; a collapsed row hides the tabs rather than overlap anything. The container, its slots
 * and other widgets never move. Pure geometry in GUI pixels, unit-tested.
 */
object TabLayout {
    const val ID = "qol.inventory_tabs"
    const val TAB = 22
    /** The compact tab height: an item icon and its frame (§8.1). */
    const val COMPACT = 18
    const val GAP = 2
    const val STEP = TAB + GAP
    /** Fewer slots than this is not a usable tab bar. */
    const val MIN_CAPACITY = 2
    /** A paged row needs Previous, at least one tab and Next. */
    const val MIN_PAGED = 3
    /** Above Inventory Search (200); keeps space before Search when both do not fit (Q-GUI2, recommended). */
    const val ORDER = 100
    const val PRIORITY = 20

    enum class Side { ABOVE, HIDDEN }

    /**
     * @property capacity how many slots fit in the row; with more tabs, two of them are Previous and Next
     * @property height the tabs' height: [TAB], or [COMPACT] in a compact row
     */
    data class Placement(val side: Side, val x: Int, val y: Int, val capacity: Int, val height: Int) {
        fun slotX(i: Int): Int = x + i * STEP
        fun slotY(i: Int): Int = y
    }

    @JvmField
    val HIDDEN_PLACEMENT = Placement(Side.HIDDEN, 0, 0, 0, 0)

    /** The width [slots] tab slots need. */
    @JvmStatic
    fun width(slots: Int): Int = slots * STEP - GAP

    /**
     * Inventory Tabs' contribution for a container [imageWidth] wide with [count] tabs. Not [visible] (feature off,
     * gate off, no other container): no space is reserved. The row wants the container's width and needs two slots,
     * or Previous, a tab and Next when [count] does not fit in two.
     */
    @JvmStatic
    fun contribution(imageWidth: Int, count: Int, visible: Boolean): GuiContribution {
        val min = width(if (count <= MIN_CAPACITY) MIN_CAPACITY else MIN_PAGED)
        return GuiContribution(ID, ORDER, PRIORITY, TAB, COMPACT, maxOf(min, imageWidth), min, GuiAlign.START,
            visible)
    }

    /** The tabs inside the coordinator's [allocation] (null or without a rectangle: hidden). */
    @JvmStatic
    fun inRow(allocation: GuiAllocation?, count: Int): Placement {
        val r = allocation?.rect ?: return HIDDEN_PLACEMENT
        val capacity = maxOf(0, (r.width + GAP) / STEP)
        val usable = if (count <= capacity) capacity >= MIN_CAPACITY else capacity >= MIN_PAGED
        val height = if (allocation.state == GuiSlotState.COMPACT) COMPACT else TAB
        return if (usable) Placement(Side.ABOVE, r.x, r.y, capacity, height) else HIDDEN_PLACEMENT
    }

    /** Whether [count] tabs need Previous and Next in a row of [capacity] slots. */
    @JvmStatic
    fun paged(count: Int, capacity: Int): Boolean = count > capacity

    /** Tabs shown on one page: every slot, or all but Previous and Next. */
    @JvmStatic
    fun perPage(count: Int, capacity: Int): Int = if (count <= capacity) capacity else maxOf(1, capacity - 2)

    /** The number of pages for [count] tabs; the last page may hold fewer. */
    @JvmStatic
    fun pages(count: Int, capacity: Int): Int {
        if (capacity <= 0) return 1
        val per = perPage(count, capacity)
        return maxOf(1, (count + per - 1) / per)
    }

    /**
     * The page after the row's capacity changed (resize, GUI scale, a row appearing or leaving): the page holding the
     * first tab shown before, so the view does not jump to the first page; then moved to the page holding [activeIndex]
     * if that tab would be off-page.
     */
    @JvmStatic
    fun repage(activeIndex: Int, page: Int, oldCapacity: Int, newCapacity: Int, count: Int): Int {
        if (page < 0 || oldCapacity <= 0) return pageFor(activeIndex, page, count, newCapacity)
        val first = page * perPage(count, oldCapacity)
        val anchored = minOf(first / perPage(count, newCapacity), pages(count, newCapacity) - 1)
        return pageFor(activeIndex, anchored, count, newCapacity)
    }

    /**
     * The page to show: [remembered] when it is valid and shows [activeIndex] (or nothing is active), else the page
     * holding [activeIndex], else the first.
     */
    @JvmStatic
    fun pageFor(activeIndex: Int, remembered: Int, count: Int, capacity: Int): Int {
        val pages = pages(count, capacity)
        val per = perPage(count, capacity)
        val activePage = if (activeIndex >= 0) minOf(activeIndex / per, pages - 1) else -1
        if (remembered in 0 until pages && (activePage < 0 || activePage == remembered)) return remembered
        return maxOf(0, activePage)
    }
}

/**
 * Tab order (§8.1, revised 2026-12-01): by world position only, so the same containers are always in the same order,
 * whichever is open and wherever the player stands. Positions are canonical (a double chest's smaller half), sorted by
 * X, then Z, then Y. The level is implicit: discovery reads only the player's level.
 */
object TabOrder {
    @JvmField
    val POSITION: Comparator<BlockPos> = compareBy<BlockPos>({ it.x }, { it.z }, { it.y })
}

/** Why a tab click is refused (§6.2), checked before any packet is sent; null means it may be sent. */
enum class Refusal(val key: String) {
    PENDING("pending"),
    CURSOR("cursor"),
    DRAG("drag"),
    SNEAK("sneak"),
    SPECTATOR("spectator"),
    UNAVAILABLE("unavailable");

    companion object {
        /**
         * The first reason that applies, in order of the player's ability to fix it. [inReach] covers a target that
         * is gone, replaced, in another level or out of the client's block reach.
         */
        @JvmStatic
        fun check(pending: Boolean, cursorEmpty: Boolean, dragging: Boolean, sneaking: Boolean, spectator: Boolean,
                  inReach: Boolean): Refusal? = when {
            pending -> PENDING
            spectator -> SPECTATOR
            !cursorEmpty -> CURSOR
            dragging -> DRAG
            sneaking -> SNEAK
            !inReach -> UNAVAILABLE
            else -> null
        }
    }
}
