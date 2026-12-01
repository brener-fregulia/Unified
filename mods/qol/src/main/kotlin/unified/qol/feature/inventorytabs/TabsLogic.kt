package unified.qol.feature.inventorytabs

import net.minecraft.core.BlockPos

/**
 * Where the tabs go on a container screen (inventory-tabs-v1.md §8.1, revised 2026-12-01). Pure geometry in GUI pixels,
 * unit-tested for every screen size. Tabs are always one horizontal row attached to the container's top edge, for
 * every screen; they never move to a side column. Tabs are [TAB] px wide and [TAB] px tall, or [COMPACT] px tall when
 * the space above the container is shorter; with less room than that, or fewer than [MIN_CAPACITY] slots, the tabs
 * are hidden rather than overlap anything. The container, its slots and other widgets never move.
 */
object TabLayout {
    const val TAB = 22
    /** The compact tab height: an item icon and its frame (§8.1). */
    const val COMPACT = 18
    const val GAP = 2
    const val STEP = TAB + GAP
    /** Fewer slots than this is not a usable tab bar. */
    const val MIN_CAPACITY = 2
    /** A paged row needs Previous, at least one tab and Next. */
    const val MIN_PAGED = 3

    enum class Side { ABOVE, HIDDEN }

    /**
     * @property capacity how many slots fit in the row; with more tabs, two of them are Previous and Next
     * @property height the tabs' height: [TAB], or [COMPACT] when the space above the container is short
     */
    data class Placement(val side: Side, val x: Int, val y: Int, val capacity: Int, val height: Int) {
        fun slotX(i: Int): Int = x + i * STEP
        fun slotY(i: Int): Int = y
    }

    @JvmField
    val HIDDEN_PLACEMENT = Placement(Side.HIDDEN, 0, 0, 0, 0)

    /**
     * @param rowEnd the right end of free space in the row above, in screen x (the first other widget there, e.g.
     *   the Inventory Search field), or `left + imageWidth` when nothing is in the way
     * @param count how many tabs there are
     */
    @JvmStatic
    fun place(left: Int, top: Int, imageWidth: Int, rowEnd: Int, count: Int): Placement {
        val height = when {
            top >= TAB -> TAB
            top >= COMPACT -> COMPACT
            else -> return HIDDEN_PLACEMENT
        }
        val end = minOf(rowEnd, left + imageWidth)
        val capacity = maxOf(0, (end - left + GAP) / STEP)
        val usable = if (count <= capacity) capacity >= MIN_CAPACITY else capacity >= MIN_PAGED
        return if (usable) Placement(Side.ABOVE, left, top - height, capacity, height) else HIDDEN_PLACEMENT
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
