package net.fabricmc.fabric.api.client.event.lifecycle.v1;

import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.Minecraft;
import unified.client.LoaderHooks;

/** Facade for the shared scenarios. */
public final class ClientTickEvents {
    public static final Event<EndTick> END_CLIENT_TICK =
            Event.of(listener -> LoaderHooks.get().onTick(listener::onEndTick));

    private ClientTickEvents() {
    }

    @FunctionalInterface
    public interface EndTick {
        void onEndTick(Minecraft minecraft);
    }
}
