package unified.mlspike.neoforge;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.GameShuttingDownEvent;
import unified.mlspike.SpikeClientHooks;
import unified.mlspike.SpikeCommon;
import unified.mlspike.client.SpikeClient;
import unified.settings.platform.SettingsPlatform;
import unified.settings.platform.demo.SettingsSeamDemo;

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
        // MDA1b: production Unified Settings code through its two loader seams (settings-seams project).
        SettingsPlatform.install(new NeoForgeSettingsPlatform());
        long start = System.nanoTime();
        SettingsSeamDemo.run().forEach(SpikeCommon::put);
        SpikeCommon.put("settings.demo_micros", Long.toString((System.nanoTime() - start) / 1000));
    }
}
