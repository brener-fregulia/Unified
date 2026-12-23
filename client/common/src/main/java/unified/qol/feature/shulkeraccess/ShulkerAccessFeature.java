package unified.qol.feature.shulkeraccess;

import java.util.Objects;
import unified.qol.core.Feature;
import unified.qol.core.FeatureContext;
import unified.qol.core.FeatureDescriptor;
import unified.qol.core.SettingsSnapshot;

/**
 * Shulker Access (shulker-access-v1.md, SA2). Hooks are installed once, on the first enable, and act only while the
 * feature is active and the server granted {@code unified:shulker_access}; without the grant every gesture falls
 * through to vanilla and the other features, and Shulker Preview stays read-only.
 */
public final class ShulkerAccessFeature implements Feature {
    private static volatile FeatureContext active;

    private final Runnable installHooks;
    private boolean hooksInstalled;

    public ShulkerAccessFeature() {
        this(() -> ShulkerAccessHooks.install());
    }

    ShulkerAccessFeature(Runnable installHooks) {
        this.installHooks = Objects.requireNonNull(installHooks, "installHooks");
    }

    @Override
    public FeatureDescriptor descriptor() {
        return ShulkerAccessSettings.DESCRIPTOR;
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
    }

    /** The current effective settings, or {@code null} while the feature is inactive. */
    public static SettingsSnapshot activeSettings() {
        FeatureContext context = active;
        return context == null ? null : context.settings();
    }
}
