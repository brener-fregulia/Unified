package unified.qol.core.gui

/**
 * MG1 of the modular inventory GUI (modular-inventory-gui-v1.md §2–§5): pure, Minecraft-free geometry for Unified
 * contributions stacked in the band above a container screen's image. The coordinator owns geometry only; each
 * feature draws, handles input and focuses its own widgets inside the rectangle it receives. The vanilla container is
 * never moved: the band is the space between the screen top and `containerTop`. All values are GUI-scaled pixels.
 */

/** A rectangle in screen GUI pixels. Empty when width or height is 0. */
data class GuiRect(val x: Int, val y: Int, val width: Int, val height: Int) {
    val right: Int get() = x + width
    val bottom: Int get() = y + height
    val isEmpty: Boolean get() = width <= 0 || height <= 0

    fun intersects(o: GuiRect): Boolean =
        !isEmpty && !o.isEmpty && x < o.right && o.x < right && y < o.bottom && o.y < bottom
}

enum class GuiAlign { START, END }

/**
 * What a feature declares (spec §2.1). Smaller [order] is drawn higher (farther from the container); [priority]
 * decides who keeps space when not everything fits (lower gives up first). [inset] narrows the row's span by that many
 * pixels on each side of the container (for example Search keeps to the slot columns, 7 px in); 0 is the full width.
 */
data class GuiContribution @JvmOverloads constructor(
    val id: String,
    val order: Int,
    val priority: Int,
    val preferredHeight: Int,
    val compactHeight: Int,
    val preferredWidth: Int,
    val minWidth: Int,
    val align: GuiAlign = GuiAlign.START,
    val visible: Boolean = true,
    val inset: Int = 0,
) {
    init {
        require(ID.matches(id)) { "contribution id must be a stable lowercase id: $id" }
        require(compactHeight in 1..preferredHeight) { "$id: 0 < compactHeight <= preferredHeight" }
        require(minWidth in 1..preferredWidth) { "$id: 0 < minWidth <= preferredWidth" }
        require(inset >= 0) { "$id: inset >= 0" }
    }

    companion object {
        private val ID = Regex("[a-z0-9_]+(\\.[a-z0-9_]+)*")
    }
}

/** The screen facts a layout depends on. [obstacles] are other visible widgets the rows must not cover. */
data class GuiLayoutInput(
    val screenWidth: Int,
    val screenHeight: Int,
    val containerLeft: Int,
    val containerTop: Int,
    val containerWidth: Int,
    val obstacles: List<GuiRect> = emptyList(),
)

enum class GuiSlotState {
    /** Preferred height. */
    FULL,
    /** Compact height. */
    COMPACT,
    /** Visible but no room: the feature uses its own fallback (for example an icon) or shows nothing. */
    COLLAPSED,
    /** Not visible: no space reserved. */
    HIDDEN,
}

data class GuiAllocation(val id: String, val state: GuiSlotState, val rect: GuiRect?) {
    val placed: Boolean get() = rect != null
}

data class GuiLayout(val allocations: List<GuiAllocation>) {
    fun of(id: String): GuiAllocation? = allocations.firstOrNull { it.id == id }
}

object InventoryLayoutCoordinator {
    /** Between rows, and between the lowest row and the container. */
    const val GAP = 2

    /**
     * Deterministic: the same input and contributions (in any list order) give the same layout. Steps (spec §5):
     * every remaining row full; else every remaining row compact; else the lowest-priority row collapses and the
     * steps repeat. A row whose free width (after obstacles) is under its minimum width also collapses.
     */
    @JvmStatic
    fun layout(input: GuiLayoutInput, contributions: List<GuiContribution>): GuiLayout {
        val ids = contributions.map { it.id }
        require(ids.size == ids.toSet().size) { "duplicate contribution id in $ids" }
        val sorted = contributions.sortedWith(compareBy({ it.order }, { it.id }))
        val result = LinkedHashMap<String, GuiAllocation>()
        sorted.filter { !it.visible }.forEach { result[it.id] = GuiAllocation(it.id, GuiSlotState.HIDDEN, null) }
        val remaining = sorted.filter { it.visible }.toMutableList()
        val left = maxOf(0, input.containerLeft)
        val right = minOf(input.screenWidth, input.containerLeft + input.containerWidth)
        // The band ends GAP above the container and never above the screen top.
        val bottom = minOf(input.containerTop, input.screenHeight) - GAP
        while (remaining.isNotEmpty()) {
            val attempt = place(remaining, false, left, right, bottom, input.obstacles)
                ?: place(remaining, true, left, right, bottom, input.obstacles)
            if (attempt is Placed) {
                attempt.rows.forEach { result[it.id] = it }
                break
            }
            val drop = (attempt as? TooNarrow)?.who ?: remaining.minWith(
                compareBy<GuiContribution>({ it.priority }, { -it.order }, { it.id }))
            remaining.remove(drop)
            result[drop.id] = GuiAllocation(drop.id, GuiSlotState.COLLAPSED, null)
        }
        return GuiLayout(sorted.map { result.getValue(it.id) })
    }

    private sealed interface Attempt
    private class Placed(val rows: List<GuiAllocation>) : Attempt
    private class TooNarrow(val who: GuiContribution) : Attempt

    /** Null when the rows do not fit vertically at this size. */
    private fun place(rows: List<GuiContribution>, compact: Boolean, left: Int, right: Int, bottom: Int,
            obstacles: List<GuiRect>): Attempt? {
        var y = bottom
        val placed = ArrayList<GuiAllocation>()
        // Stack upward from the container: the largest order sits directly above it.
        for (c in rows.asReversed()) {
            val h = if (compact) c.compactHeight else c.preferredHeight
            y -= h
            if (y < 0) {
                return null
            }
            var start = left + c.inset
            var end = right - c.inset
            for (o in obstacles) {
                if (o.isEmpty || o.y >= y + h || o.bottom <= y || o.right <= start || o.x >= end) {
                    continue
                }
                // Shorten the row from the side the obstacle is on.
                if (o.x + o.width / 2 < (start + end) / 2) {
                    start = maxOf(start, o.right + GAP)
                } else {
                    end = minOf(end, o.x - GAP)
                }
            }
            val free = end - start
            if (free < c.minWidth) {
                return TooNarrow(c)
            }
            val w = minOf(c.preferredWidth, free)
            val x = if (c.align == GuiAlign.START) start else end - w
            placed += GuiAllocation(c.id, if (compact) GuiSlotState.COMPACT else GuiSlotState.FULL, GuiRect(x, y, w, h))
            y -= GAP
        }
        return Placed(placed)
    }
}
