package unified.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;

/** A scrolling list whose rows may differ in height; vanilla's own list can since 1.21.9. */
public abstract class RowList<E extends WidgetRow<E>> extends ContainerObjectSelectionList<E> {
    protected RowList(Minecraft minecraft, int width, int height, int y, int rowHeight) {
        super(minecraft, width, height, y, rowHeight);
    }
}
