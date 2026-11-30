package unified.qol.feature.inventorytabs

/**
 * Where the tabs go on a container screen (inventory-tabs-v1.md §8.1). Pure geometry in GUI pixels, unit-tested for
 * every screen size. Tabs are [TAB] px squares, [STEP] px apart, attached outside the container image: a row above
 * it, or a column on its left or right side. The container, its slots and other widgets never move.
 */
object TabLayout {
    const val TAB = 22
    const val GAP = 2
    const val STEP = TAB + GAP
    /** Fewer slots than this is not a usable tab bar (one tab and the page button). */
    const val MIN_CAPACITY = 2

    enum class Side { ABOVE, LEFT, RIGHT, HIDDEN }

    /**
     * @property capacity how many tab slots fit; tabs beyond it are paged ([page])
     * @property dx, dy the step from one slot to the next
     */
    data class Placement(val side: Side, val x: Int, val y: Int, val capacity: Int, val dx: Int, val dy: Int) {
        fun slotX(i: Int): Int = x + i * dx
        fun slotY(i: Int): Int = y + i * dy
    }

    @JvmField
    val HIDDEN_PLACEMENT = Placement(Side.HIDDEN, 0, 0, 0, 0, 0)

    /**
     * @param rowEnd the right end of free space in the row above, in screen x (the first other widget there, e.g.
     *   the Inventory Search field), or `left + imageWidth` when nothing is in the way
     * @param leftBlocked the left side is in use (the recipe book is open)
     * @param count how many tabs there are
     */
    @JvmStatic
    fun place(screenWidth: Int, screenHeight: Int, left: Int, top: Int, imageWidth: Int, imageHeight: Int,
              rowEnd: Int, leftBlocked: Boolean, count: Int): Placement {
        val above = if (top >= TAB) {
            val end = minOf(rowEnd, left + imageWidth)
            Placement(Side.ABOVE, left, top - TAB, maxOf(0, (end - left + GAP) / STEP), STEP, 0)
        } else null
        val columnCapacity = maxOf(0, (minOf(imageHeight, screenHeight - top) + GAP) / STEP)
        val leftColumn = if (!leftBlocked && left - TAB - 1 >= 0) {
            Placement(Side.LEFT, left - TAB - 1, top, columnCapacity, 0, STEP)
        } else null
        val rightColumn = if (left + imageWidth + 1 + TAB <= screenWidth) {
            Placement(Side.RIGHT, left + imageWidth + 1, top, columnCapacity, 0, STEP)
        } else null
        if (above != null && above.capacity >= count && above.capacity >= MIN_CAPACITY) return above
        // Otherwise the side that shows most; ties keep the order above → left → right.
        val best = listOfNotNull(above, leftColumn, rightColumn).maxByOrNull { it.capacity }
        return if (best == null || best.capacity < MIN_CAPACITY) HIDDEN_PLACEMENT else best
    }

    /** The number of pages for [count] tabs: one slot of a full bar is the page button. */
    @JvmStatic
    fun pages(count: Int, capacity: Int): Int =
        if (count <= capacity) 1 else (count + perPage(count, capacity) - 1) / perPage(count, capacity)

    /** Tabs shown on one page. */
    @JvmStatic
    fun perPage(count: Int, capacity: Int): Int = if (count <= capacity) capacity else maxOf(1, capacity - 1)
}

/** Tab order (§8.1): a refresh keeps existing tabs where they are, drops gone ones and appends new ones. */
object TabOrder {
    @JvmStatic
    fun <K> merge(current: List<K>, fresh: List<K>): List<K> {
        val freshSet = fresh.toHashSet()
        val kept = current.filter { it in freshSet }
        val keptSet = kept.toHashSet()
        return kept + fresh.filter { it !in keptSet }
    }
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
