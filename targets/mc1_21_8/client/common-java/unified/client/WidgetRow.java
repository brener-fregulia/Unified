package unified.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;

/** A list row that contains widgets, with the place vanilla gives it since 1.21.9. Only for a {@link RowList}. */
public abstract class WidgetRow<E extends WidgetRow<E>> extends ContainerObjectSelectionList.Entry<E> {
    /** Set by the list the row is in. */
    RowList<E> rows;
    int height;

    /** Vanilla would divide by one height for every row. */
    @Override
    public boolean isMouseOver(double x, double y) {
        return rows != null && rows.rowAt(x, y) == this;
    }

    private int contentX;
    private int contentY;
    private int contentWidth;
    private int contentHeight;

    /** Draws the row; {@code hovered} is whether the mouse is over it. */
    public abstract void extractContent(GuiGraphics graphics, int mouseX, int mouseY, boolean hovered, float delta);

    /** Vanilla's own call already leaves the row's margin out of the place it gives. */
    @Override
    public final void render(GuiGraphics graphics, int index, int top, int left, int width, int height, int mouseX,
            int mouseY, boolean hovered, float delta) {
        contentX = left;
        contentY = top;
        contentWidth = width - 4;
        contentHeight = height;
        extractContent(graphics, mouseX, mouseY, hovered, delta);
    }

    public int getContentX() {
        return contentX;
    }

    public int getContentY() {
        return contentY;
    }

    public int getContentWidth() {
        return contentWidth;
    }

    public int getContentHeight() {
        return contentHeight;
    }

    public int getContentRight() {
        return contentX + contentWidth;
    }

    public int getContentBottom() {
        return contentY + contentHeight;
    }

    public int getContentYMiddle() {
        return contentY + contentHeight / 2;
    }

    public int getHeight() {
        return height;
    }
}
