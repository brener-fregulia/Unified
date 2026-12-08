package unified.client.neoforge;

import java.util.List;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import unified.client.ClientBootstrap;

/**
 * Interim NeoForge entry point of Unified Client (R1–R3; development only, never distributed). It starts the Settings
 * system with no components: QoL and Optimizations still call Fabric API and come to NeoForge with R4. Development
 * runtime tests register a synthetic provider explicitly. Client only ({@code dist = CLIENT}).
 */
@Mod(value = ClientBootstrap.MOD_ID, dist = Dist.CLIENT)
public final class UnifiedClientNeoForge {
    public UnifiedClientNeoForge(IEventBus modBus) {
        ClientBootstrap.start(new NeoForgeClientPlatform(modBus), List.of());
    }
}
