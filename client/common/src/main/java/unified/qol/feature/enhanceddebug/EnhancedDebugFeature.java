package unified.qol.feature.enhanceddebug;

import java.util.Objects;
import unified.qol.core.Feature;
import unified.qol.core.FeatureContext;
import unified.qol.core.FeatureDescriptor;
import unified.qol.core.SettingsSnapshot;

/**
 * Enhanced Debug (enhanced-debug-v1.md). Recolors vanilla debug text and draws Unified debug metrics only while this
 * feature is active; while inactive its Mixins pass everything through unchanged, so the F3 overlay, the F3 + F6
 * screen and the label look exactly like vanilla. Saved colors and metric settings are kept either way.
 */
public final class EnhancedDebugFeature implements Feature {
    private static volatile FeatureContext active;
    private static boolean installed;

    @Override
    public FeatureDescriptor descriptor() {
        return EnhancedDebugSettings.DESCRIPTOR;
    }

    @Override
    public void enable(FeatureContext context) {
        active = Objects.requireNonNull(context, "context");
        if (!installed) {
            installed = true;
            EnhancedDebugHooks.install();
        }
    }

    @Override
    public void disable() {
        active = null;
        EnhancedDebugHooks.disabled();
    }

    public static boolean isActive() {
        return active != null;
    }

    /** The current settings, or null while inactive. */
    static SettingsSnapshot settings() {
        FeatureContext context = active;
        return context == null ? null : context.settings();
    }
}
