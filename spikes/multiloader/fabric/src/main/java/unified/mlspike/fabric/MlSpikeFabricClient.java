package unified.mlspike.fabric;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import unified.mlspike.SpikeClientHooks;
import unified.mlspike.client.SpikeClient;

public final class MlSpikeFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        SpikeClient.init(FabricPlatform.INSTANCE, new SpikeClientHooks() {
            @Override
            public void onClientTick(Runnable action) {
                ClientTickEvents.END_CLIENT_TICK.register(client -> action.run());
            }

            @Override
            public void onClientStopping(Runnable action) {
                ClientLifecycleEvents.CLIENT_STOPPING.register(client -> action.run());
            }
        });
    }
}
