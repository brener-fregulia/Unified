package unified.settings.ui

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.ContainerObjectSelectionList
import net.minecraft.client.gui.components.events.GuiEventListener
import net.minecraft.client.gui.narration.NarratableEntry
import net.minecraft.network.chat.Component
import net.minecraft.util.FormattedCharSequence

/**
 * The scrolling Home panel (unified-settings-integration.md §22.2): a heading, the installed modules with their
 * description and an Open button, and the workspace preferences. Rows have their own heights; text wraps; controls sit
 * on the right, like a module's setting rows.
 */
class HomeList(minecraft: Minecraft, width: Int, height: Int, y: Int, private val rowWidth: Int) :
    ContainerObjectSelectionList<HomeList.Row>(minecraft, width, height, y, 24) {

    fun setRows(rows: List<Row>) {
        clearEntries()
        for (row in rows) addEntry(row, row.rowHeight)
        setScrollAmount(0.0)
    }

    /** The rows' widgets; for development game tests. */
    fun widgets(): List<AbstractWidget> = children().flatMap { it.widgets }

    /** The rows' main texts; for development game tests. */
    fun texts(): List<Component> = children().mapNotNull { it.text }

    override fun getRowLeft(): Int = x + 6

    override fun getRowWidth(): Int = rowWidth

    override fun scrollBarX(): Int = right - 6

    /** One row: wrapped [lines] on the left (each with its color) and [widgets] on the right. */
    class Row(
        private val font: Font,
        val text: Component?,
        private val lines: List<Pair<FormattedCharSequence, Int>>,
        val widgets: List<AbstractWidget>,
        val rowHeight: Int,
        private val gapAbove: Int = 0,
    ) : ContainerObjectSelectionList.Entry<Row>() {

        override fun extractContent(g: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, hovered: Boolean, delta: Float) {
            var right = contentRight
            for (widget in widgets.asReversed()) {
                right -= widget.width
                widget.x = right
                widget.y = contentY + gapAbove + (contentHeight - gapAbove - widget.height) / 2
                widget.extractRenderState(g, mouseX, mouseY, delta)
                right -= 4
            }
            val textHeight = lines.size * (font.lineHeight + 1)
            var y = contentY + gapAbove + (contentHeight - gapAbove - textHeight) / 2 + 1
            for ((line, color) in lines) {
                g.text(font, line, contentX, y, color, true)
                y += font.lineHeight + 1
            }
        }

        override fun children(): List<GuiEventListener> = widgets

        override fun narratables(): List<NarratableEntry> = widgets
    }

    companion object {
        const val TEXT: Int = -0x1
        val HEADING: Int = 0xFFFFD866.toInt()
        val MUTED: Int = 0xFFA8A8A8.toInt()

        /**
         * A row of [parts] (each a text and its color), wrapped to the width left of [widgets]; at least as tall as
         * the widgets.
         */
        fun row(font: Font, width: Int, parts: List<Pair<Component, Int>>, widgets: List<AbstractWidget> = emptyList(),
                gapAbove: Int = 0): Row {
            val controls = widgets.sumOf { it.width + 4 }
            val textWidth = maxOf(40, width - controls - 6)
            val lines = parts.flatMap { (text, color) -> font.split(text, textWidth).map { it to color } }
            val height = maxOf(if (widgets.isEmpty()) 0 else 22, lines.size * (font.lineHeight + 1) + 6) + gapAbove
            return Row(font, parts.firstOrNull()?.first, lines, widgets, height, gapAbove)
        }
    }
}
