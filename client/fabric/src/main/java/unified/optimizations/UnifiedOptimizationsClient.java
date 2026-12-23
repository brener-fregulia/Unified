package unified.optimizations;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.optimizations.core.Optimizations;
import unified.optimizations.core.OptimizationsConfig;
import unified.optimizations.fastquit.PendingSaves;
import unified.optimizations.mixin.MinecraftAccessor;
import unified.client.ClientComponent;
import unified.client.ClientPlatform;
import unified.settings.api.UnifiedSettingsProvider;
import unified.settings.transfer.ConfigPart;

/**
 * Unified: Optimizations as a component of Unified Client (docs/optimizations/README.md; R1): loads the configuration
 * and wires the FastQuit tick. Fast IP Ping and FastQuit act through their Mixins, which check
 * {@link Optimizations#isActive} each time. It never depends on Unified: QoL. Its component id stays {@value #MOD_ID},
 * the former mod id (configuration directory, translation keys, Mixin configuration).
 */
public final class UnifiedOptimizationsClient implements ClientComponent {
    public static final String MOD_ID = "unified_optimizations";
    private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public String id() {
        return MOD_ID;
    }

    @Override
    public ConfigPart configPart() {
        return new ConfigPart(MOD_ID, OptimizationsConfig.SCHEMA_VERSION, "modmenu.nameTranslation." + MOD_ID);
    }

    @Override
    public UnifiedSettingsProvider createSettingsProvider() {
        return new OptimizationsSettingsProvider();
    }

    @Override
    public void start(ClientPlatform platform) {
        Optimizations.start(OptimizationsPaths.configFile(platform.configDir()), platform::isModLoaded);
        PendingSaves.Rendering.setRenderer(minecraft -> {
            RenderSystem.pumpEvents(((MinecraftAccessor) minecraft).unifiedOptimizations$sdlEventHandler());
            ((MinecraftAccessor) minecraft).unifiedOptimizations$renderFrame(false);
        });
        ClientTickEvents.END_CLIENT_TICK.register(PendingSaves::tick);
        LOGGER.info(StartupReport.message(platform.configDir(), Optimizations.activeCount()));
    }
}
