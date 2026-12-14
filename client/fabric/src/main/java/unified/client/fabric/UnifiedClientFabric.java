package unified.client.fabric;

import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import unified.client.ClientBootstrap;
import unified.optimizations.UnifiedOptimizationsClient;
import unified.qol.QolUnifiedClient;

/**
 * The one Fabric entry point of Unified Client (mod id {@code unified_client}). It lists the components explicitly,
 * in their fixed order (Optimizations, then QoL, then the Unified Server Settings module, SC9.3), and hands them to {@link ClientBootstrap}; the client stops them
 * when it stops.
 */
public final class UnifiedClientFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientBootstrap bootstrap = ClientBootstrap.start(new FabricClientPlatform(),
                List.of(new UnifiedOptimizationsClient(), new QolUnifiedClient(),
                        new unified.serversettings.UnifiedServerSettingsComponent()));
        ClientLifecycleEvents.CLIENT_STOPPING.register(minecraft -> bootstrap.stop());
    }
}
