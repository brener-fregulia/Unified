package unified.qol.feature.foodhud;

import unified.client.LoaderHooks;


/**
 * Installs the Food HUD's registrations once, on the first enable. Fabric and vanilla offer no way to remove them,
 * so each one checks {@link FoodHudFeature#activeSettings()} and does nothing while the feature is inactive. The F3
 * line is no vanilla debug entry since ED2.1: it is the {@link FoodDebugMetric}, registered at client start-up.
 */
final class FoodHudHooks {
    private FoodHudHooks() {
    }

    static void install() {
        LoaderHooks.get().tooltip(FoodTooltip.class, FoodTooltipComponent::new);
    }
}
