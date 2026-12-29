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
 * ScreenDragMixin} asks). Every feature adds its listeners to the same screen, so only a new initialization forgets them,
 * never another feature's registration. Only the screen last initialized has listeners. Render thread only.
 */
public final class ScreenDrags {
    private record Listener(Order order, Predicate<MouseButtonEvent> test) {
    }

    private static Screen screen;
    private static List<Listener> listeners = List.of();

    private ScreenDrags() {
    }

    /** A screen is about to be initialized, for the first time or again: the earlier listeners are gone. */
    public static void beforeInit() {
        screen = null;
        listeners = List.of();
    }

    public static void allow(Screen opened, Order order, Predicate<MouseButtonEvent> listener) {
        List<Listener> all = screen == opened ? new ArrayList<>(listeners) : new ArrayList<>();
        all.add(new Listener(order, listener));
        all.sort(Comparator.comparing(Listener::order)); // stable: the same order runs as added
        screen = opened;
        listeners = all;
    }

    /** Whether the screen may see the drag; the first listener that says no is the last one asked. */
    public static boolean allowed(Screen dragged, MouseButtonEvent event) {
        if (dragged != screen) {
            return true;
        }
        for (Listener listener : listeners) {
            if (!listener.test().test(event)) {
                return false;
            }
        }
        return true;
    }
}
