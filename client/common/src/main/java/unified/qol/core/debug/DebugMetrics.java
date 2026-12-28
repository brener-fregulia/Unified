package unified.qol.core.debug;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The small registry of Unified debug metrics (enhanced-debug-v1.md §6.1), filled once during client start-up, in
 * registration order. It holds descriptions only; settings and rendering belong to Enhanced Debug.
 *
 * <p>Every Unified-owned debug output is a metric registered here [Approved 2026-12-22, ED2.1]: no feature adds a
 * vanilla debug entry of its own, so the vanilla F3 + F6 screen lists only vanilla and third-party entries and the
 * Unified metrics are configured together in the Enhanced Statistics settings.
 */
public final class DebugMetrics {
    public static final Pattern ID = Pattern.compile("[a-z0-9_]{1,64}");
    /**
     * Where metric settings live (enhanced-debug-v1.md §4.3): Enhanced Debug owns and stores them, in its
     * {@link #METRICS} map, entries {@link #MODE} and {@link #RGB}; the Enhanced Statistics settings present them.
     * Shared here so the settings UI needs no feature class.
     */
    public static final String OWNER = "enhanced_debug";
    public static final String PRESENTER = "enhanced_statistics";
    public static final String METRICS = "metrics";
    public static final String COLORS = "colors";
    public static final String MODE = "mode";
    public static final String RGB = "rgb";
    /** The color vanilla draws debug text with; the default of a metric without a palette color. */
    public static final int VANILLA_RGB = 0xE0E0E0;
    private static final List<DebugMetric> REGISTERED = new ArrayList<>();

    private DebugMetrics() {
    }

    /** Adds a metric; a second metric with the same id is rejected. */
    public static synchronized void register(DebugMetric metric) {
        if (!ID.matcher(metric.id()).matches()) {
            throw new IllegalArgumentException("Invalid debug metric id " + metric.id());
        }
        if (find(metric.id()).isPresent()) {
            throw new IllegalArgumentException("Duplicate debug metric " + metric.id());
        }
        REGISTERED.add(metric);
    }

    public static synchronized List<DebugMetric> all() {
        return List.copyOf(REGISTERED);
    }

    public static synchronized Optional<DebugMetric> find(String id) {
        return REGISTERED.stream().filter(m -> m.id().equals(id)).findFirst();
    }

    /** A kind of vanilla F3 text whose color Unified Settings offers: its entry's id, name and color without a choice. */
    public record EntryColor(String id, String nameKey, int defaultRgb) {
    }

    private static List<EntryColor> entryColors = List.of();

    /** Set once by Enhanced Debug where Minecraft has no F3 + F6 screen for these colors (before 1.21.9). */
    public static void offerEntryColors(List<EntryColor> entries) {
        entryColors = List.copyOf(entries);
    }

    public static List<EntryColor> entryColors() {
        return entryColors;
    }
}
