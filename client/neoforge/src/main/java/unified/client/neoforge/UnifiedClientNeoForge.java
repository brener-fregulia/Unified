package unified.client.neoforge;

import java.util.List;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import unified.client.ClientBootstrap;
import unified.optimizations.UnifiedOptimizationsClient;
import unified.qol.QolUnifiedClient;
import unified.serversettings.UnifiedServerSettingsComponent;

/**
 * The one NeoForge entry point of Unified Client (R4): the same components, in the same order, as on Fabric.
 *
 * <p>NeoForge constructs mods on worker threads (MDA1b §20.4), so the constructor only adds listeners. The client
 * starts when NeoForge asks for key mappings, on the client thread: every key mapping of a component is registered in
 * time. From 1.21.5 that is while Minecraft reads its options, which is also when Fabric starts it; up to 1.21.4 it is
 * at the end of the game's constructor, after other registrations, so {@link NeoForgeHooks} makes those by itself.
 * Client only ({@code dist = CLIENT}).
 */
@Mod(value = ClientBootstrap.MOD_ID, dist = Dist.CLIENT)
public final class UnifiedClientNeoForge {
    public UnifiedClientNeoForge(IEventBus modBus) {
        NeoForgeHooks hooks = new NeoForgeHooks(modBus);
        modBus.addListener((RegisterKeyMappingsEvent event) -> hooks.registering(event, () -> {
            ClientBootstrap bootstrap = ClientBootstrap.start(new NeoForgeClientPlatform(hooks),
                    List.of(new UnifiedOptimizationsClient(), new QolUnifiedClient(),
                            new UnifiedServerSettingsComponent()));
            ClientLifecycle.stopping(bootstrap::stop);
        }));
    }
}
