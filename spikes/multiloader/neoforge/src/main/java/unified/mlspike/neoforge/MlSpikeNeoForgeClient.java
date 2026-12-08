package unified.mlspike.neoforge;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.GameShuttingDownEvent;
import unified.mlspike.SpikeClientHooks;
import unified.mlspike.SpikeCommon;
import unified.mlspike.client.SpikeClient;

/** Client entry point: explicit listeners (no @EventBusSubscriber class scanning). */
@Mod(value = SpikeCommon.MOD_ID, dist = Dist.CLIENT)
public final class MlSpikeNeoForgeClient {
    public MlSpikeNeoForgeClient() {
        SpikeClient.init(NeoForgePlatform.INSTANCE, new SpikeClientHooks() {
            @Override
            public void onClientTick(Runnable action) {
                NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> action.run());
            }

            @Override
            public void onClientStopping(Runnable action) {
                NeoForge.EVENT_BUS.addListener((GameShuttingDownEvent event) -> action.run());
            }
        });
    }
}
