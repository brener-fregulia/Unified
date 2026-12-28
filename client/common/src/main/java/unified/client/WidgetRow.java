package unified.client;

import net.minecraft.client.gui.components.ContainerObjectSelectionList;

/**
 * A list row that contains widgets: Minecraft tells it its place and asks it to draw its content. Before 1.21.9 vanilla has neither
 * the place nor rows of different heights, so an older target has its own version of this class.
 */
public abstract class WidgetRow<E extends WidgetRow<E>> extends ContainerObjectSelectionList.Entry<E> {
}
