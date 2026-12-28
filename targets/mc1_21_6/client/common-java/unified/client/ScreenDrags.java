package unified.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.gui.screens.Screen;
import unified.client.ScreenHooks.Order;
import unified.client.era.MouseButtonEvent;

/**
 * Who may stop a mouse drag before the screen sees it, for Fabric before 1.21.7, whose API has no such event ({@code
 * ScreenDragMixin} asks). Only the screen last opened has listeners. Render thread only.
 */
public final class ScreenDrags {
    private record Listener(Order order, Predicate<MouseButtonEvent> test) {
    }

    private static Screen screen;
    private static List<Listener> listeners = List.of();

    private ScreenDrags() {
    }

    /** The screen is initialized again: its earlier listeners are gone. */
    public static void reset(Screen opened) {
        screen = opened;
        listeners = new ArrayList<>();
    }

    public static void allow(Screen opened, Order order, Predicate<MouseButtonEvent> listener) {
        if (screen == opened) {
            listeners.add(new Listener(order, listener));
            listeners.sort(Comparator.comparing(Listener::order)); // stable: the same order runs as added
        }
    }

    /** Whether the screen may see the drag; the first listener that says no is the last one asked. */
    public static boolean allowed(Screen dragged, double x, double y, int button) {
        if (dragged != screen || listeners.isEmpty()) {
            return true;
        }
        MouseButtonEvent event = MouseButtonEvent.of(x, y, button);
        for (Listener listener : List.copyOf(listeners)) {
            if (!listener.test().test(event)) {
                return false;
            }
        }
        return true;
    }
}
