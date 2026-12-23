package unified.client.neoforge;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import unified.client.neoforge.mixin.ScreenAccessor;

/**
 * The widgets of a screen as one live list. Minecraft keeps three lists (input and Tab order, drawing, narration); a
 * change here changes all three, at the matching place. NeoForge's own event can only append.
 */
final class ScreenWidgets extends AbstractList<AbstractWidget> {
    private final List<GuiEventListener> children;
    private final List<Renderable> renderables;
    private final List<NarratableEntry> narratables;

    ScreenWidgets(Screen screen) {
        children = ((ScreenAccessor) screen).unifiedClient$children();
        renderables = screen.renderables;
        narratables = ((ScreenAccessor) screen).unifiedClient$narratables();
    }

    private List<AbstractWidget> widgets() {
        List<AbstractWidget> widgets = new ArrayList<>(children.size());
        for (GuiEventListener child : children) {
            if (child instanceof AbstractWidget widget) {
                widgets.add(widget);
            }
        }
        return widgets;
    }

    @Override
    public AbstractWidget get(int index) {
        return widgets().get(index);
    }

    @Override
    public int size() {
        return widgets().size();
    }

    @Override
    public void add(int index, AbstractWidget widget) {
        List<AbstractWidget> widgets = widgets();
        if (index == widgets.size()) {
            children.add(widget);
            renderables.add(widget);
            narratables.add(widget);
        } else {
            AbstractWidget next = widgets.get(index);
            before(children, next, widget);
            before(renderables, next, widget);
            before(narratables, next, widget);
        }
        modCount++;
    }

    private static <T> void before(List<T> list, T next, T widget) {
        int at = list.indexOf(next);
        list.add(at < 0 ? list.size() : at, widget);
    }

    @Override
    public AbstractWidget remove(int index) {
        AbstractWidget widget = get(index);
        children.remove(widget);
        renderables.remove(widget);
        narratables.remove(widget);
        modCount++;
        return widget;
    }

    @Override
    public AbstractWidget set(int index, AbstractWidget widget) {
        AbstractWidget old = remove(index);
        add(index, widget);
        return old;
    }
}
