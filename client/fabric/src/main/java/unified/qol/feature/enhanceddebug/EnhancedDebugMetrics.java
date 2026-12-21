package unified.qol.feature.enhanceddebug;

import unified.qol.core.debug.DebugMetrics;

/** Registers Enhanced Debug's metrics at client start-up, so their settings rows exist before the feature runs. */
public final class EnhancedDebugMetrics {
    private EnhancedDebugMetrics() {
    }

    public static void register() {
        DebugMetrics.register(EntityCountMetric.INSTANCE);
    }
}
