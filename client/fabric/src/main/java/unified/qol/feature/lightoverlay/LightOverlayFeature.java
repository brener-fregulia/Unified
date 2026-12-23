package unified.qol.feature.lightoverlay;

import java.util.Objects;
import unified.qol.core.Feature;
import unified.qol.core.FeatureContext;
import unified.qol.core.FeatureDescriptor;

/**
 * Numeric Light Overlay (light-overlay-v1.md). Its key mapping and hooks exist from startup and act only while the
 * feature is active and the player turned the numbers on.
 */
public final class LightOverlayFeature implements Feature {
    private static volatile FeatureContext active;

    @Override
    public FeatureDescriptor descriptor() {
        return LightOverlaySettings.DESCRIPTOR;
    }

    @Override
    public void enable(FeatureContext context) {
        active = Objects.requireNonNull(context, "context");
    }

    @Override
    public void disable() {
        active = null;
        LightOverlayHooks.featureDisabled();
    }

    /** The running feature's context, or null while inactive. */
    static FeatureContext active() {
        return active;
    }
}
