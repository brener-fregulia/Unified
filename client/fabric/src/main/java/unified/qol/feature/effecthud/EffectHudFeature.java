package unified.qol.feature.effecthud;

import java.util.Objects;
import unified.qol.core.Feature;
import unified.qol.core.FeatureContext;
import unified.qol.core.FeatureDescriptor;
import unified.qol.core.SettingsSnapshot;

/**
 * Effect HUD (effect-hud-v1.md). The Mixin is always applied and the tick and connection callbacks are registered once,
 * on the first enable; they only act while this feature is active, so enabling and disabling is LIVE. Disabling
 * forgets every tracked duration; on re-enable the first observed durations are the new baselines.
 */
public final class EffectHudFeature implements Feature {
    private static volatile FeatureContext active;

    private final Runnable installHooks;
    private boolean hooksInstalled;

    public EffectHudFeature() {
        // Resolved only on the first enable, so loading the registry does not load rendering classes.
        this(() -> EffectHudHooks.install());
    }

    EffectHudFeature(Runnable installHooks) {
        this.installHooks = Objects.requireNonNull(installHooks, "installHooks");
    }

    @Override
    public FeatureDescriptor descriptor() {
        return EffectHudSettings.DESCRIPTOR;
    }

    @Override
    public void enable(FeatureContext context) {
        Objects.requireNonNull(context, "context");
        if (!hooksInstalled) {
            installHooks.run();
            hooksInstalled = true;
        }
        active = context;
    }

    @Override
    public void disable() {
        active = null;
        EffectHudState.TRACKER.clear();
    }

    /** The current effective settings, or {@code null} while the feature is inactive. */
    public static SettingsSnapshot activeSettings() {
        FeatureContext context = active;
        return context == null ? null : context.settings();
    }
}
