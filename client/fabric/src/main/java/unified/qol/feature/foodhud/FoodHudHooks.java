package unified.qol.feature.foodhud;

import net.fabricmc.fabric.api.client.rendering.v1.ClientTooltipComponentCallback;

/**
 * Installs the Food HUD's registrations once, on the first enable. Fabric and vanilla offer no way to remove them,
 * so each one checks {@link FoodHudFeature#activeSettings()} and does nothing while the feature is inactive. The F3
 * line is no vanilla debug entry since ED2.1: it is the {@link FoodDebugMetric}, registered at client start-up.
 */
final class FoodHudHooks {
    private FoodHudHooks() {
    }

    static void install() {
        ClientTooltipComponentCallback.EVENT.register(data ->
                data instanceof FoodTooltip food ? new FoodTooltipComponent(food) : null);
    }
}
