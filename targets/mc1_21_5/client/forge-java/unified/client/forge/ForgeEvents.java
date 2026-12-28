package unified.client.forge;

import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;

/**
 * Forge's one game event bus. Before Forge 56 (Minecraft 1.21.6) an event class has no {@code BUS} of its own; the build
 * turns the shared sources' {@code SomeEvent.BUS.addListener(...)} into calls of this class (build.gradle).
 */
public final class ForgeEvents {
    private ForgeEvents() {
    }

    public static <T extends Event> void on(Class<T> type, Consumer<T> listener) {
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, type, listener);
    }

    /** A listener of an event it may cancel: it answers whether to. */
    public static <T extends Event> void cancelling(Class<T> type, Predicate<T> listener) {
        on(type, event -> {
            if (listener.test(event)) {
                event.setCanceled(true);
            }
        });
    }
}
