package unified.qol.feature.unifiedsearch;

import java.util.Objects;
import unified.qol.core.Feature;
import unified.qol.core.FeatureContext;
import unified.qol.core.FeatureDescriptor;

/**
 * Unified Search (unified-search-v1.md). The two search Mixins and the resource reload listener are installed once
 * and act only while this feature is active, so switching it is LIVE: the next search in the creative inventory or
 * the recipe book follows the switch. Switching drops every prepared snapshot and name table, so nothing prepared
 * while it was on is used after it is turned on again.
 */
public final class UnifiedSearchFeature implements Feature {
    private static volatile boolean active;

    @Override
    public FeatureDescriptor descriptor() {
        return UnifiedSearchSettings.DESCRIPTOR;
    }

    @Override
    public void enable(FeatureContext context) {
        Objects.requireNonNull(context, "context");
        UnifiedSearchResources.invalidate();
        active = true;
    }

    @Override
    public void disable() {
        active = false;
        UnifiedSearchResources.invalidate();
    }

    public static boolean isActive() {
        return active;
    }
}
