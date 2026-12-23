package unified.qol.feature.containeraccess;

import java.util.Objects;
import unified.qol.core.Feature;
import unified.qol.core.FeatureContext;
import unified.qol.core.FeatureDescriptor;

/** Container Access (container-access-v1.md). Its Mixin acts only while the feature is active. */
public final class ContainerAccessFeature implements Feature {
    private static volatile FeatureContext active;

    @Override
    public FeatureDescriptor descriptor() {
        return ContainerAccessSettings.DESCRIPTOR;
    }

    @Override
    public void enable(FeatureContext context) {
        active = Objects.requireNonNull(context, "context");
    }

    @Override
    public void disable() {
        active = null;
    }

    /** The running feature's context, or null while inactive. */
    static FeatureContext active() {
        return active;
    }
}
