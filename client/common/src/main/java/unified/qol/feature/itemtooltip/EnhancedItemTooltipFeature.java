package unified.qol.feature.itemtooltip;

import java.util.Objects;
import unified.qol.core.Feature;
import unified.qol.core.FeatureContext;
import unified.qol.core.FeatureDescriptor;
import unified.qol.core.SettingsSnapshot;

/**
 * Enhanced Item Tooltip (enhanced-item-tooltip-v1.md). Its Mixins are always applied and change tooltips only while
 * this feature is active, so enabling and disabling is LIVE; off, tooltips are exactly vanilla's.
 */
public final class EnhancedItemTooltipFeature implements Feature {
    private static volatile FeatureContext active;

    @Override
    public FeatureDescriptor descriptor() {
        return EnhancedItemTooltipSettings.DESCRIPTOR;
    }

    @Override
    public void enable(FeatureContext context) {
        active = Objects.requireNonNull(context, "context");
    }

    @Override
    public void disable() {
        active = null;
    }

    /** The current effective settings, or {@code null} while the feature is inactive. */
    public static SettingsSnapshot activeSettings() {
        FeatureContext context = active;
        return context == null ? null : context.settings();
    }
}
