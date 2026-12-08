package unified.qol.feature.inventorysearch

import unified.qol.core.gui.GuiAlign
import unified.qol.core.gui.GuiAllocation
import unified.qol.core.gui.GuiContribution
import unified.qol.core.gui.GuiRect
import unified.qol.core.gui.GuiSlotState

/**
 * Where the search control goes on a container screen (modular-inventory-gui-v1.md §17–§18, MG2–MG3;
 * inventory-search-v1.md §16). The row directly above the container is Search's allocation in the screen's shared
 * layout snapshot (`InventoryLayouts`, the same one Inventory Tabs reads); this object only declares the contribution
 * and adds Search's own fallbacks when the coordinator collapses the row. Pure geometry in GUI pixels, unit-tested. Minecraft 26.3
 * facts (verified in the bytecode): titles are drawn at (titleLabelX, 6) with a 9 px font; the first slot row's border
 * starts at y 17; slots span x 7–169 of a 176 px container; `topPos = (height − imageHeight) / 2`.
 */
object SearchFieldLayout {
    const val ID = "qol.inventory_search"
    const val HEIGHT = 12
    const val MAX_WIDTH = 88
    const val MIN_WIDTH = 50
    const val ICON_SIZE = 12
    /** The title row's top; a box there ends at y 16, above the slot borders at y 17. */
    const val ROW_Y = 4
    const val GAP = 4
    /** The inner margin of a 176 px container (slots span x 7–169). */
    const val MARGIN = 7

    /**
     * Search's row: nearest the container (order 200, below Inventory Tabs' 100) and the first to give up space
     * (priority 10, Q-GUI2 recommended); within the slot columns ([MARGIN] in from each side), right-aligned.
     */
    @JvmField
    val CONTRIBUTION = contribution(true)

    /** The contribution; not [visible] (feature off) reserves no space. */
    @JvmStatic
    fun contribution(visible: Boolean): GuiContribution =
        GuiContribution(ID, 200, 10, HEIGHT, HEIGHT, MAX_WIDTH, MIN_WIDTH, GuiAlign.END, visible, MARGIN)

    /** Which screens get Search (support only; placement no longer depends on it). */
    enum class Kind { CONTAINER, INVENTORY }

    enum class Placement {
        /** The coordinator's row above the container. */
        ROW,
        /** Collapsed, with room for the search icon at the right end of the title row (nothing detected there). */
        ICON,
        /** Collapsed, no safe place: no widget; Ctrl+F may still open the field ([expanded]) on request. */
        NONE,
    }

    /** A rectangle in screen GUI coordinates; [state] is the coordinator's decision for the row. */
    data class Box(val x: Int, val y: Int, val width: Int, val height: Int, val placement: Placement,
            val state: GuiSlotState)

    /**
     * @param allocation Search's allocation in the shared snapshot (not HIDDEN: the feature is on)
     * @param obstacles visible widgets of other mods and vanilla (the snapshot's), in screen coordinates
     * @param titleX the title's x inside the container (`titleLabelX`); [titleWidth] 0 when there is none
     */
    @JvmStatic
    fun plan(allocation: GuiAllocation, left: Int, top: Int, imageWidth: Int, obstacles: List<GuiRect>, titleX: Int,
            titleWidth: Int): Box {
        val a = allocation
        val r = a.rect
        if (r != null) {
            return Box(r.x, r.y, r.width, r.height, Placement.ROW, a.state)
        }
        val icon = GuiRect(left + imageWidth - MARGIN - ICON_SIZE, top + ROW_Y, ICON_SIZE, ICON_SIZE)
        val clearOfTitle = left + titleX + titleWidth + GAP <= icon.x
        return if (clearOfTitle && obstacles.none { it.intersects(icon) }) {
            Box(icon.x, icon.y, ICON_SIZE, ICON_SIZE, Placement.ICON, a.state)
        } else {
            Box(icon.x, icon.y, 0, 0, Placement.NONE, a.state)
        }
    }

    /**
     * The field opened on request (Ctrl+F or the icon) when the row has no room: the title row's right part, above the
     * slots. Null when a detected widget is there, so it is never drawn over another control.
     */
    @JvmStatic
    fun expanded(left: Int, top: Int, imageWidth: Int, obstacles: List<GuiRect>): GuiRect? {
        val right = left + imageWidth - MARGIN
        val width = minOf(MAX_WIDTH, imageWidth - 2 * MARGIN)
        val box = GuiRect(right - width, top + ROW_Y, width, HEIGHT)
        return if (obstacles.none { it.intersects(box) }) box else null
    }
}
