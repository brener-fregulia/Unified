package unified.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;
import unified.client.ScreenHooks.Order;

/** Every feature registers on its own, as with the loaders' own events (Fabric before 1.21.7). */
class ScreenDragsTest {
    private final Screen screen = new Screen(Component.empty()) { };
    private final List<String> asked = new ArrayList<>();

    private void feature(Screen on, Order order, String name, boolean allows) {
        ScreenDrags.allow(on, order, event -> {
            asked.add(name);
            return allows;
        });
    }

    private boolean drag(Screen on) {
        asked.clear();
        return ScreenDrags.allowed(on, null);
    }

    @Test
    void aLaterFeatureKeepsTheEarlierOnes() {
        ScreenDrags.beforeInit();
        feature(screen, Order.NORMAL, "tweaks", true);
        feature(screen, Order.VIEW, "tabs", true);
        feature(screen, Order.FIRST, "access", true);
        assertTrue(drag(screen));
        assertEquals(List.of("access", "tabs", "tweaks"), asked);
    }

    @Test
    void theFirstRefusalEndsTheDrag() {
        ScreenDrags.beforeInit();
        feature(screen, Order.FIRST, "access", false);
        feature(screen, Order.NORMAL, "tweaks", true);
        assertFalse(drag(screen));
        assertEquals(List.of("access"), asked);
    }

    @Test
    void aNewInitializationForgetsTheListeners() {
        ScreenDrags.beforeInit();
        feature(screen, Order.FIRST, "old", false);
        ScreenDrags.beforeInit();
        assertTrue(drag(screen));
        feature(screen, Order.FIRST, "new", true);
        assertTrue(drag(screen));
        assertEquals(List.of("new"), asked);
    }

    @Test
    void anotherScreenIsNotAsked() {
        ScreenDrags.beforeInit();
        feature(screen, Order.FIRST, "access", false);
        assertTrue(drag(new Screen(Component.empty()) { }));
        assertEquals(List.of(), asked);
    }
}
