package unified.client.forge;

import java.util.List;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.GameShuttingDownEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import unified.client.ClientBootstrap;
import unified.optimizations.UnifiedOptimizationsClient;
import unified.qol.QolUnifiedClient;
import unified.serversettings.UnifiedServerSettingsComponent;

/**
 * The one Forge entry point of Unified Client (R4): the same components, in the same order, as on Fabric and NeoForge.
 * Like NeoForge, Forge constructs mods on worker threads, so the client starts later, when Forge asks for key mappings
 * on the client thread. Client only ({@code clientSideOnly} in mods.toml).
 */
@Mod(ClientBootstrap.MOD_ID)
public final class UnifiedClientForge {
    public UnifiedClientForge() {
        if (FMLEnvironment.dist.isClient()) {
            Client.install();
        }
    }

    /** Apart, so a dedicated server that gets this file anyway loads no client class. */
    private static final class Client {
        static void install() {
            ForgeHooks hooks = new ForgeHooks();
            RegisterKeyMappingsEvent.BUS.addListener(event -> hooks.registering(event, () -> {
                ClientBootstrap bootstrap = ClientBootstrap.start(new ForgeClientPlatform(hooks),
                        List.of(new UnifiedOptimizationsClient(), new QolUnifiedClient(),
                                new UnifiedServerSettingsComponent()));
                GameShuttingDownEvent.BUS.addListener(stopping -> bootstrap.stop());
            }));
        }
    }
}
