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

    /** Default visibility. */
    default MetricMode defaultMode() {
        return MetricMode.OFF;
    }

    /** Whether the metric may show under reduced debug info; like most vanilla entries, it may not. */
    default boolean allowedWithReducedDebugInfo() {
        return false;
    }

    /** The localized F3 lines for this frame; never null, may be empty. Called on the render thread. */
    List<String> lines();
}
