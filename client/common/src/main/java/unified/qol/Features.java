package unified.qol;

import unified.qol.core.BuildProfile;
import unified.qol.core.Feature;
import unified.qol.core.FeatureRegistry;
import unified.qol.feature.armorhud.ArmorHudFeature;
import unified.qol.feature.chatheads.ChatHeadsFeature;
import unified.qol.feature.effecthud.EffectHudFeature;
import unified.qol.feature.enhancedstats.EnhancedStatsFeature;
import unified.qol.feature.foodhud.FoodHudFeature;
import unified.qol.feature.itemtooltip.EnhancedItemTooltipFeature;
import unified.qol.feature.inventorysearch.InventorySearchFeature;
import unified.qol.feature.inventorytabs.InventoryTabsFeature;
import unified.qol.feature.keyboardmap.KeyboardMapFeature;
import unified.qol.feature.mousetweaks.MouseTweaksFeature;
import unified.qol.feature.shulkerpreview.ShulkerPreviewFeature;
import unified.qol.feature.soundcontrol.SoundControlFeature;
import unified.qol.feature.targetinfo.TargetInfoFeature;
import unified.qol.feature.unifiedsearch.UnifiedSearchFeature;
import unified.qol.feature.zoom.ZoomFeature;
import java.util.List;

/** The production feature list. Features are registered here explicitly (M0 §3.5). */
public final class Features {
    private Features() {
    }

    public static FeatureRegistry createRegistry() {
        return createRegistry(BuildProfile.PRODUCTION, List.of());
    }

    /**
     * Production features followed by those only this build has.
     *
     * @throws IllegalStateException if a feature's maturity does not belong where it was registered
     */
    public static FeatureRegistry createRegistry(BuildProfile profile, List<Feature> additional) {
        FeatureRegistry.Builder builder = FeatureRegistry.builder();
        builder.register(new FoodHudFeature());
        builder.register(new ChatHeadsFeature());
        builder.register(new KeyboardMapFeature());
        builder.register(new TargetInfoFeature());
        builder.register(new SoundControlFeature());
        builder.register(new ShulkerPreviewFeature());
        builder.register(new unified.qol.feature.shulkeraccess.ShulkerAccessFeature());
        builder.register(new ZoomFeature());
        builder.register(new MouseTweaksFeature());
        builder.register(new InventorySearchFeature());
        builder.register(new UnifiedSearchFeature());
        builder.register(new InventoryTabsFeature());
        builder.register(new EnhancedStatsFeature());
        builder.register(new unified.qol.feature.enhanceddebug.EnhancedDebugFeature());
        builder.register(new EffectHudFeature());
        builder.register(new ArmorHudFeature());
        builder.register(new EnhancedItemTooltipFeature());
        builder.register(new unified.qol.feature.lightoverlay.LightOverlayFeature());
        builder.register(new unified.qol.feature.containeraccess.ContainerAccessFeature());
        additional.forEach(builder::register);
        FeatureRegistry registry = builder.build();
        for (Feature feature : registry.features()) {
            require(additional.contains(feature) ? profile : BuildProfile.PRODUCTION, feature);
        }
        return registry;
    }

    private static void require(BuildProfile profile, Feature feature) {
        if (!profile.permits(feature.maturity())) {
            throw new IllegalStateException("Feature " + feature.descriptor().id() + " is " + feature.maturity()
                    + " and may not be in a " + profile + " build");
        }
    }
}
