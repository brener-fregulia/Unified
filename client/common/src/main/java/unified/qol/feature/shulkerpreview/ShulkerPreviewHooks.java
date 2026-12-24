package unified.qol.feature.shulkerpreview;

import unified.client.LoaderHooks;


/**
 * Registers the tooltip component once, on the first enable. No loader offers a way to remove it; it only turns
 * {@link ShulkerTooltip} data into a component, and that data exists only while the feature is active.
 */
final class ShulkerPreviewHooks {
    private ShulkerPreviewHooks() {
    }

    static void install() {
        LoaderHooks.get().tooltip(ShulkerTooltip.class, ShulkerTooltipComponent::new);
    }
}
