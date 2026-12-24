package unified.qol.core.debug;

import java.util.List;

/**
 * A Unified-owned real-time debug metric (enhanced-debug-v1.md §6.1). Metrics are not vanilla debug entries: they are
 * never added to the game's debug entry registry or its debug-profile.json, and their mode and color live in the
 * Unified configuration. Enhanced Debug draws them inside the vanilla F3 pipeline; Enhanced Statistics lists them in
 * its settings.
 */
public interface DebugMetric {
    /** Stable id, {@code [a-z0-9_]+}; also the configuration key. */
    String id();

    /** Translation key of the metric's name. */
    String nameKey();

    /** Default color, 0xRRGGBB. */
    int defaultRgb();

    /** Default visibility; every metric Unified ships defaults to Overlay (enhanced-debug-v1.md §6.2, ED2.1). */
    default MetricMode defaultMode() {
        return MetricMode.OVERLAY;
    }

    /**
     * The feature whose data the metric shows, or {@code null}. While that feature is off the metric draws nothing and
     * its settings row is dimmed; its mode and color stay with the other metrics.
     */
    default String featureId() {
        return null;
    }

    /** Whether the metric may show under reduced debug info; like most vanilla entries, it may not. */
    default boolean allowedWithReducedDebugInfo() {
        return false;
    }

    /**
     * The localized F3 lines for this frame; never null, may be empty (then nothing is drawn). Called on the render
     * thread.
     */
    List<String> lines();
}
