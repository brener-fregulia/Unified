package unified.qol;

import unified.qol.core.CoreRuntime;
import unified.qol.feature.keyboardmap.KeyboardMapHooks;
import unified.qol.core.FeatureRegistry;
import unified.qol.core.config.ConfigurationService;
import unified.qol.core.BuildProfile;
import unified.qol.core.Feature;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.client.ClientComponent;
import unified.client.ClientPlatform;
import unified.qol.ui.screen.QolSettingsProvider;
import unified.settings.api.UnifiedSettingsProvider;
import unified.settings.transfer.ConfigPart;

/**
 * Unified: QoL as a component of Unified Client (R1): started once by {@code ClientBootstrap}, after Settings. Its
 * component id stays {@value #MOD_ID}, the former mod id, which names its configuration directory, translation keys,
 * asset namespace and Mixin configuration.
 */
public final class QolUnifiedClient implements ClientComponent {
    public static final String MOD_ID = "qol_unified";
    private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static CoreRuntime core;

    /** The running Core; available after client initialization. */
    public static CoreRuntime core() {
        if (core == null) {
            throw new IllegalStateException("Unified: QoL is not initialized");
        }
        return core;
    }

    /** The Unified Client configuration service, with its production migrations (schema 2 since ED2.1). */
    public static ConfigurationService configuration(Path configFile, FeatureRegistry registry) {
        return new ConfigurationService(configFile, registry,
                unified.qol.core.debug.DebugMetricMigration.production(FabricLoader.getInstance().getGameDir()),
                new unified.qol.core.config.ConfigFileSystem(), java.time.Clock.systemUTC());
    }

    private static List<Feature> additional(String entrypoint) {
        return FabricLoader.getInstance().getEntrypoints(entrypoint, AdditionalFeatures.class).stream()
                .flatMap(source -> source.features().stream()).toList();
    }

    @Override
    public String id() {
        return MOD_ID;
    }

    @Override
    public ConfigPart configPart() {
        return new ConfigPart(MOD_ID, unified.qol.core.debug.DebugMetricMigration.CURRENT_VERSION, "modmenu.nameTranslation." + MOD_ID);
    }

    @Override
    public UnifiedSettingsProvider createSettingsProvider() {
        return new QolSettingsProvider();
    }

    @Override
    public void start(ClientPlatform platform) {
        // 0. The optional server companion channel (Target Info §22) must be registered before any feature starts
        // (Target Info installs its receiver when enabled) and before any connection. Registration only; no traffic.
        unified.qol.core.companion.CompanionClient.registerPayloadTypes();
        // The integrated server's own companion (SC8): answers only its host, never with Unified Server Fabric loaded.
        unified.qol.core.companion.IntegratedHost.register();
        // 1. Features are registered explicitly in Features. Only a preview or development build has others, and only
        // there are their entrypoints looked up (docs/development/build-profiles.md).
        BuildProfile profile = BuildProfile.current(platform.isDevelopmentEnvironment());
        List<Feature> additional = new ArrayList<>();
        if (profile != BuildProfile.PRODUCTION) {
            additional.addAll(additional(AdditionalFeatures.PREVIEW));
            if (profile == BuildProfile.DEVELOPMENT) {
                additional.addAll(additional(AdditionalFeatures.DEVELOPMENT));
            }
            LOGGER.warn("Unified {} build: {} additional features", profile, additional.size());
        }
        // The Unified debug metrics' descriptions exist before any feature starts, so the Enhanced Statistics settings
        // list them even while Enhanced Debug is off (enhanced-debug-v1.md §6.1). Descriptions only; nothing runs.
        unified.qol.feature.enhanceddebug.EnhancedDebugMetrics.register();
        unified.qol.core.debug.DebugMetrics.register(unified.qol.feature.foodhud.FoodDebugMetric.INSTANCE);
        FeatureRegistry registry = Features.createRegistry(profile, additional);
        // 2–6. Load configuration, detect installed conflicts, resolve choices, initialize the lifecycle
        // and start enabled features.
        Path configFile = platform.configDir().resolve(MOD_ID).resolve("config.json");
        // Fabric calls client initializers on the client (render) thread; it becomes the Core's owner thread.
        // The global experimental gate (Unified Settings Home) is read before any feature starts, and only when an
        // experimental feature exists; a change on Home starts or stops experimental features at once.
        // Schema 2 (ED2.1) moves the Food HUD's F3 line to a Unified debug metric; the step reads, never writes, the
        // vanilla debug profile.
        core = CoreRuntime.start(registry, configuration(configFile, registry), platform::isModLoaded,
                Thread.currentThread(), unified.settings.api.ExperimentalFeatures::enabled);
        unified.settings.api.ExperimentalFeatures.addListener(() -> core.refreshExperimentalGate());
        // The shared Unified Settings key opens the workspace; a custom binding of the former QoL key moves to it.
        unified.qol.ui.screen.LegacyKeyMigration.register();
        // Fabric only accepts key mappings during client start, so this one exists even while the feature is off;
        // it opens nothing then.
        KeyboardMapHooks.registerKeyMapping();
        unified.qol.feature.zoom.ZoomHooks.register();
        unified.qol.feature.lightoverlay.LightOverlayHooks.register();
        unified.qol.feature.mousetweaks.MouseTweaksHooks.register();
        unified.qol.feature.inventorysearch.InventorySearchHooks.register();
        // Unified Search: its Mixins are always installed and act only while it is on; the reload listener only
        // advances its resource generation while it is off (unified-search-v1.md §9).
        unified.qol.search.item.ItemSearchResources.register();
        unified.qol.feature.unifiedsearch.UnifiedSearchFeature.registerHooks();
        unified.qol.feature.unifiedsearch.ViewerNotices.register();
        // Both register their row with the shared inventory layout (modular-inventory-gui-v1.md §18); order is free.
        unified.qol.feature.inventorytabs.InventoryTabsHooks.register();
        // Settings comparisons (settings-ux-v1.md §8): small drawers, shown in the settings even while a feature is
        // off; their rendering classes load only when the settings panel draws them.
        unified.qol.feature.foodhud.FoodHudComparison.register();
        unified.qol.feature.shulkerpreview.ShulkerComparison.register();
        unified.qol.feature.targetinfo.TargetInfoComparison.register();
        unified.qol.feature.inventorytabs.InventoryTabsComparison.register();
        unified.qol.feature.effecthud.EffectHudComparison.register();
        unified.qol.feature.armorhud.ArmorHudComparison.register();
        unified.qol.feature.itemtooltip.EnhancedItemTooltipComparison.register();
        unified.qol.feature.chatheads.ChatHeadsComparison.register();
        unified.qol.feature.inventorysearch.InventorySearchComparison.register();
        KeyboardMapHooks.registerAction();
        unified.qol.feature.soundcontrol.SoundControlHooks.registerAction();
        LOGGER.info("Unified: QoL initialized successfully ({} features).", registry.features().size());
    }
}
