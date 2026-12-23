package unified.qol.feature.enhancedstats;

/**
 * The unit groups of Minecraft 26.3's statistic formatters (enhanced-statistics-v1.md §2.2), in display order. A
 * statistic's group comes from its formatter: {@code TIME} (ticks), {@code DISTANCE} (centimeters),
 * {@code DIVIDE_BY_TEN} (tenths of a health point), {@code DEFAULT} (a plain count), anything else (a mod's own
 * formatter).
 */
public enum StatUnit {
    TIME("time"),
    DISTANCE("distance"),
    DAMAGE("damage"),
    COUNT("count"),
    OTHER("other");

    private final String id;

    StatUnit(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }
}
