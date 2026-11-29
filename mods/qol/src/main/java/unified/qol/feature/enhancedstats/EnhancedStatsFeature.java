package unified.qol.feature.enhancedstats;

import java.util.Objects;
import unified.qol.core.Feature;
import unified.qol.core.FeatureContext;
import unified.qol.core.FeatureDescriptor;
import unified.qol.core.SettingsSnapshot;

/**
 * Enhanced Statistics (enhanced-statistics-v1.md). Its Mixin replaces vanilla's Statistics screen only while this
 * feature is active, so the switch is LIVE: the next Statistics screen follows it, with no restart.
 */
public final class EnhancedStatsFeature implements Feature {
    private static volatile FeatureContext active;

    @Override
    public FeatureDescriptor descriptor() {
        return EnhancedStatsSettings.DESCRIPTOR;
    }

    @Override
    public void enable(FeatureContext context) {
        active = Objects.requireNonNull(context, "context");
    }

    @Override
    public void disable() {
        active = null;
    }

    public static boolean isActive() {
        return active != null;
    }

    /** The current settings, or null while inactive. */
    static SettingsSnapshot settings() {
        FeatureContext context = active;
        return context == null ? null : context.settings();
    }

    /** The remembered screen preferences (defaults while inactive or unreadable). */
    @SuppressWarnings("unchecked")
    public static StatsPrefs prefs() {
        SettingsSnapshot s = settings();
        if (s == null) {
            return StatsPrefs.DEFAULTS;
        }
        return StatsPrefs.read(s.getEnum(EnhancedStatsSettings.LAST_TAB),
                s.getBoolean(EnhancedStatsSettings.HIDE_ZEROS),
                (java.util.Map<String, java.util.Map<String, Object>>) s.get(EnhancedStatsSettings.VIEW));
    }
}
