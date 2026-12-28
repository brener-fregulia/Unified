package unified.client.neoforge;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.GameShuttingDownEvent;

/** When the client has started and when it stops: NeoForge 21.4 has no events of its own for these. */
final class ClientLifecycle {
    private ClientLifecycle() {
    }

    /** At the start of the first tick, which follows the client's start directly. */
    static void started(Consumer<Minecraft> listener) {
        AtomicBoolean done = new AtomicBoolean();
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Pre event) -> {
            if (done.compareAndSet(false, true)) {
                listener.accept(Minecraft.getInstance());
            }
        });
    }

    static void stopping(Runnable listener) {
        NeoForge.EVENT_BUS.addListener((GameShuttingDownEvent event) -> listener.run());
    }
}
