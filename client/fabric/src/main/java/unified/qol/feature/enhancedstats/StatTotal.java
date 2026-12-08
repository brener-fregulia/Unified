package unified.qol.feature.enhancedstats;

/**
 * An exact sum of counters (enhanced-statistics-v1.md §4.1). Each source is an {@code int} that Minecraft saturates
 * at {@code Integer.MAX_VALUE}; the sum is a {@code long}, and {@code saturated} says a source hit the cap, so the true
 * total is at least {@code sum} ("≥" on screen). {@code sources} counts the contributing counters.
 */
public record StatTotal(long sum, boolean saturated, int sources) {
    /** Sums the non-negative values; negative values mean "not applicable" and are skipped, never read as 0. */
    public static StatTotal of(Iterable<Integer> values) {
        long sum = 0;
        boolean saturated = false;
        int sources = 0;
        for (int v : values) {
            if (v < 0) {
                continue;
            }
            sum += v;
            sources++;
            if (v == Integer.MAX_VALUE) {
                saturated = true;
            }
        }
        return new StatTotal(sum, saturated, sources);
    }
}
