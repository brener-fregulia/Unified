package unified.client.neoforge;

import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.lifecycle.ClientStartedEvent;
import net.neoforged.neoforge.client.event.lifecycle.ClientStoppingEvent;
import net.neoforged.neoforge.common.NeoForge;

/** When the client has started and when it stops (version adapter). */
final class ClientLifecycle {
    private ClientLifecycle() {
    }

    static void started(Consumer<Minecraft> listener) {
        NeoForge.EVENT_BUS.addListener((ClientStartedEvent event) -> listener.accept(Minecraft.getInstance()));
    }

    static void stopping(Runnable listener) {
        NeoForge.EVENT_BUS.addListener((ClientStoppingEvent event) -> listener.run());
    }
}
