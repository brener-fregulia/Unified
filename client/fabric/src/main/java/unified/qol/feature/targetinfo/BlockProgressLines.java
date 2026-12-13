package unified.qol.feature.targetinfo;

import java.util.ArrayList;
import java.util.List;
import unified.protocol.capability.BlockProgress;
import unified.protocol.time.TimedSnapshot;

/**
 * Lines for a server block-progress reading (TI-B1, target-info-v1.md §26). Pure. A percentage appears only when the
 * server sent the total; a countdown that has run out (or whose clock looks inconsistent) is omitted until the next
 * answer, never guessed; a frozen server shows the remaining time as paused.
 */
final class BlockProgressLines {
    static final String P = "qol_unified.target_info.progress.";
    static final String COOKING = P + "cooking";
    static final String FUEL = P + "fuel";
    static final String FUEL_PERCENT = P + "fuel_percent";
    static final String BREWING = P + "brewing";
    static final String BREWING_PERCENT = P + "brewing_percent";
    static final String BREWING_FUEL = P + "brewing_fuel";
    static final String BEES = P + "bees";
    static final String OUTPUT = P + "output";
    static final String PAGE = P + "page";
    static final String PAUSED = P + "paused";

    private BlockProgressLines() {
    }

    static List<DetailLine> of(BlockProgress data, long gameTime, float tickRate) {
        List<DetailLine> lines = new ArrayList<>();
        switch (data) {
            case BlockProgress.Furnace f -> {
                if (f.cooking()) {
                    Object left = left(f.cook(), gameTime, tickRate);
                    if (left != null) {
                        lines.add(DetailLine.of(COOKING, percent(f.cook(), gameTime, f.cookTotal()), left));
                    }
                }
                if (f.lit()) {
                    Object left = left(f.fuel(), gameTime, tickRate);
                    if (left != null) {
                        lines.add(f.fuelTotal() > 0
                                ? DetailLine.of(FUEL_PERCENT, 100 - percent(f.fuel(), gameTime, f.fuelTotal()), left)
                                : DetailLine.of(FUEL, left));
                    }
                }
            }
            case BlockProgress.Brewing b -> {
                if (b.brewing()) {
                    Object left = left(b.brew(), gameTime, tickRate);
                    if (left != null) {
                        lines.add(b.brewTotal() > 0
                                ? DetailLine.of(BREWING_PERCENT, percent(b.brew(), gameTime, b.brewTotal()), left)
                                : DetailLine.of(BREWING, left));
                    }
                }
                lines.add(DetailLine.of(BREWING_FUEL, b.fuel()));
            }
            case BlockProgress.Hive h -> lines.add(DetailLine.of(BEES, h.occupants(), h.capacity()));
            case BlockProgress.Comparator c -> lines.add(DetailLine.of(OUTPUT, c.output()));
            case BlockProgress.Lectern l -> {
                if (l.hasBook()) {
                    lines.add(DetailLine.of(PAGE, l.page() + 1, l.pages()));
                }
            }
        }
        return lines;
    }

    /** Remaining time as {@code m:ss}, a paused form, or {@code null} when it ran out or the clock is inconsistent. */
    private static Object left(TimedSnapshot s, long gameTime, float tickRate) {
        TimedSnapshot.Estimate e = s.estimate(gameTime);
        return switch (e.kind()) {
            case COUNTING -> TrialChambers.duration(e.remainingTicks(), tickRate);
            case FROZEN -> DetailLine.of(PAUSED, TrialChambers.duration(e.remainingTicks(), tickRate));
            case ELAPSED, INCONSISTENT -> null;
        };
    }

    /** Completed share of {@code total}, 0–100, from the estimated remaining ticks. */
    static int percent(TimedSnapshot s, long gameTime, int total) {
        long remaining = Math.min(total, s.estimate(gameTime).remainingTicks());
        return (int) Math.clamp((total - remaining) * 100 / total, 0, 100);
    }
}
