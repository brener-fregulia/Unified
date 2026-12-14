package unified.settings.ui;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;

/**
 * The scrolling Home panel (unified-settings-integration.md §22.2): a heading, the installed modules with their
 * description and an Open button, and the workspace preferences. Rows have their own heights; text wraps; controls sit
 * on the right, like a module's setting rows.
 */
public final class HomeList extends ContainerObjectSelectionList<HomeList.Row> {
    public static final int TEXT = 0xFFFFFFFF;
    public static final int HEADING = 0xFFFFD866;
    public static final int MUTED = 0xFFA8A8A8;

    private final int rowWidth;

    public HomeList(Minecraft minecraft, int width, int height, int y, int rowWidth) {
        super(minecraft, width, height, y, 24);
        this.rowWidth = rowWidth;
    }

    public void setRows(List<Row> rows) {
        clearEntries();
        for (Row row : rows) {
            addEntry(row, row.rowHeight());
        }
        setScrollAmount(0.0);
    }

    /** The rows' widgets; for development game tests. */
    public List<AbstractWidget> widgets() {
        List<AbstractWidget> widgets = new ArrayList<>();
        for (Row row : children()) {
            widgets.addAll(row.widgets());
        }
        return widgets;
    }

    /** Every text part of every row; for development game tests. */
    public List<Component> texts() {
        List<Component> texts = new ArrayList<>();
        for (Row row : children()) {
            texts.addAll(row.texts());
        }
        return texts;
    }

    @Override
    public int getRowLeft() {
        return getX() + 6;
    }

    @Override
    public int getRowWidth() {
        return rowWidth;
    }

    @Override
    protected int scrollBarX() {
        return getRight() - 6;
    }

    /** One text of a row and its color. */
    public record Part(Component text, int color) {
    }

    /** One wrapped line and its color. */
    private record Line(FormattedCharSequence text, int color) {
    }

    /**
     * A row of {@code parts}, wrapped to the width left of {@code widgets}; at least as tall as the widgets, plus
     * {@code gapAbove}.
     */
    public static Row row(Font font, int width, List<Part> parts, List<AbstractWidget> widgets, int gapAbove) {
        int controls = 0;
        for (AbstractWidget widget : widgets) {
            controls += widget.getWidth() + 4;
        }
        int textWidth = Math.max(40, width - controls - 6);
        List<Line> lines = new ArrayList<>();
        for (Part part : parts) {
            for (FormattedCharSequence line : font.split(part.text(), textWidth)) {
                lines.add(new Line(line, part.color()));
            }
        }
        int height = Math.max(widgets.isEmpty() ? 0 : 22, lines.size() * (font.lineHeight + 1) + 6) + gapAbove;
        return new Row(font, parts.stream().map(Part::text).toList(), lines, List.copyOf(widgets), height, gapAbove);
    }

    /** One row: wrapped lines on the left (each with its color) and widgets on the right. */
    public static final class Row extends ContainerObjectSelectionList.Entry<Row> {
        private final Font font;
        private final List<Component> texts;
        private final List<Line> lines;
        private final List<AbstractWidget> widgets;
        private final int rowHeight;
        private final int gapAbove;

        private Row(Font font, List<Component> texts, List<Line> lines, List<AbstractWidget> widgets, int rowHeight,
                int gapAbove) {
            this.font = font;
            this.texts = texts;
            this.lines = lines;
            this.widgets = widgets;
            this.rowHeight = rowHeight;
            this.gapAbove = gapAbove;
        }

        /** The row's first text, or null. */
        public @Nullable Component text() {
            return texts.isEmpty() ? null : texts.getFirst();
        }

        /** Every text of the row, in order. */
        public List<Component> texts() {
            return texts;
        }

        public List<AbstractWidget> widgets() {
            return widgets;
        }

        public int rowHeight() {
            return rowHeight;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor g, int mouseX, int mouseY, boolean hovered, float delta) {
            int right = getContentRight();
            for (int i = widgets.size() - 1; i >= 0; i--) {
                AbstractWidget widget = widgets.get(i);
                right -= widget.getWidth();
                widget.setX(right);
                widget.setY(getContentY() + gapAbove + (getContentHeight() - gapAbove - widget.getHeight()) / 2);
                widget.extractRenderState(g, mouseX, mouseY, delta);
                right -= 4;
            }
            int textHeight = lines.size() * (font.lineHeight + 1);
            int y = getContentY() + gapAbove + (getContentHeight() - gapAbove - textHeight) / 2 + 1;
            for (Line line : lines) {
                g.text(font, line.text(), getContentX(), y, line.color(), true);
                y += font.lineHeight + 1;
            }
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return widgets;
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return widgets;
        }
    }
}
