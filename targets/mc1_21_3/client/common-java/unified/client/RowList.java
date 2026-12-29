package unified.client;

import java.util.Collection;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import org.jetbrains.annotations.Nullable;
import unified.client.era.MouseButtonEvent;

/**
 * A scrolling list whose rows may differ in height. Vanilla's lists before 1.21.9 have one height for all rows, so this
 * one places, draws, scrolls to and finds its rows itself, where 1.21.9's would.
 */
public abstract class RowList<E extends WidgetRow<E>> extends ContainerObjectSelectionList<E> {
    private static final int MARGIN = 2;
    private @Nullable E hoveredRow;

    protected RowList(Minecraft minecraft, int width, int height, int y, int rowHeight) {
        super(minecraft, width, height, y, rowHeight);
    }

    @Override
    protected int addEntry(E row) {
        return addEntry(row, itemHeight);
    }

    protected int addEntry(E row, int height) {
        row.rows = this;
        row.height = height;
        return super.addEntry(row);
    }

    @Override
    public void replaceEntries(Collection<E> rows) {
        for (E row : rows) {
            row.rows = this;
            row.height = itemHeight;
        }
        super.replaceEntries(rows);
    }

    @Override
    protected int getMaxPosition() {
        return heightBefore(getItemCount()) + 2 * MARGIN;
    }

    private int heightBefore(int index) {
        int height = 0;
        for (int i = 0; i < index; i++) {
            height += children().get(i).height;
        }
        return height;
    }

    @Override
    public int getRowLeft() {
        return getX() + width / 2 - getRowWidth() / 2;
    }

    @Override
    public int getRowTop(int index) {
        return getY() + MARGIN - (int) getScrollAmount() + heightBefore(index);
    }

    @Override
    public int getRowBottom(int index) {
        return getRowTop(index) + children().get(index).height;
    }

    /** The row at a point of the screen, whether the list shows it there or not, as vanilla decides it since 1.21.9. */
    @Nullable E rowAt(double x, double y) {
        if (x < getRowLeft() || x >= getRowRight()) {
            return null;
        }
        int top = getRowTop(0);
        for (E row : children()) {
            if (y >= top && y < top + row.height) {
                return row;
            }
            top += row.height;
        }
        return null;
    }

    @Override
    public Optional<GuiEventListener> getChildAt(double x, double y) {
        return Optional.ofNullable(rowAt(x, y));
    }

    /**
     * As vanilla's, which looks for the row as if all had one height, in a method nobody may change (until 1.21.4).
     * It takes the parts of a {@link MouseButtonEvent}.
     */
    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (!isValidMouseClick(button)) {
            return false;
        }
        updateScrollingState(x, y, button);
        if (!isMouseOver(x, y)) {
            return false;
        }
        E row = rowAt(x, y);
        if (row != null && row.mouseClicked(x, y, button)) {
            if (getFocused() != row && getFocused() instanceof ContainerEventHandler before) {
                before.setFocused(null);
            }
            setFocused(row);
            setDragging(true);
            return true;
        }
        return button == 0 && x >= scrollBarX() && x < scrollBarX() + 6; // the bar's own width
    }

    @Override
    protected @Nullable E getHovered() {
        return hoveredRow;
    }

    @Override
    protected void renderListItems(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        hoveredRow = isMouseOver(mouseX, mouseY) ? rowAt(mouseX, mouseY) : null;
        int top = getRowTop(0);
        for (int i = 0; i < getItemCount(); i++) {
            E row = children().get(i);
            if (top + row.height >= getY() && top <= getBottom()) {
                row.render(graphics, i, top + MARGIN, getRowLeft() + MARGIN, getRowWidth(), row.height - 2 * MARGIN,
                        mouseX, mouseY, row == hoveredRow, delta);
            }
            top += row.height;
        }
    }

    /** Where vanilla draws the bar: a list names it as since 1.21.4. */
    protected int scrollBarX() {
        return super.getScrollbarPosition();
    }

    @Override
    protected final int getScrollbarPosition() {
        return scrollBarX();
    }


    protected void scrollToEntry(E row) {
        int top = getRowTop(children().indexOf(row));
        int above = top - getY() - MARGIN;
        if (above < 0) {
            setScrollAmount(getScrollAmount() + above);
        }
        int below = top + row.height + MARGIN - getBottom();
        if (below > 0) {
            setScrollAmount(getScrollAmount() + below);
        }
    }

    @Override
    protected void ensureVisible(E row) {
        scrollToEntry(row);
    }
}
