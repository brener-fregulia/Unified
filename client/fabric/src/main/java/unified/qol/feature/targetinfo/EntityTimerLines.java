package unified.qol.feature.targetinfo;

import java.util.ArrayList;
import java.util.List;
import unified.protocol.capability.EntityTimers;
import unified.protocol.time.TimedSnapshot;

/**
 * Lines for server entity timers (TI-E1, target-info-v1.md §27), in TI-B1's compact textual style. Pure. A countdown
 * that ran out (or whose clock looks inconsistent) is omitted until the next answer; a frozen server shows it paused;
 * the conversion time is an upper bound and says so; an absent field gives no row.
 */
final class EntityTimerLines {
    static final String P = "qol_unified.target_info.timers.";
    static final String GROW_UP = P + "grow_up";
    static final String BREED = P + "breed_cooldown";
    static final String LOVE = P + "in_love";
    static final String CONVERSION = P + "conversion";
    static final String EGG = P + "egg";
    static final String SCUTE = P + "scute";
    static final String RESTOCKS = P + "restocks";
    static final String AGE_LOCKED = P + "age_locked";

    /** What the fourth timer bit means for this entity. */
    enum Lay { EGG, SCUTE, NONE }

    private EntityTimerLines() {
    }

    /**
     * @param syncedAgeLocked the client's synced vanilla age-lock flag; when set, growing up is never shown
     */
    static List<DetailLine> of(EntityTimers t, Lay lay, boolean syncedAgeLocked, long gameTime, float tickRate) {
        List<DetailLine> lines = new ArrayList<>();
        if (!syncedAgeLocked && !t.ageLocked()) {
            add(lines, GROW_UP, t.growUp(), gameTime, tickRate);
        }
        add(lines, BREED, t.breedCooldown(), gameTime, tickRate);
        add(lines, LOVE, t.inLove(), gameTime, tickRate);
        add(lines, CONVERSION, t.conversion(), gameTime, tickRate);
        if (lay != Lay.NONE) {
            add(lines, lay == Lay.EGG ? EGG : SCUTE, t.lay(), gameTime, tickRate);
        }
        if (t.restocksToday() != EntityTimers.NO_RESTOCKS) {
            lines.add(DetailLine.of(RESTOCKS, t.restocksToday()));
        }
        return lines;
    }

    /** The age-lock row: from the synced vanilla flag, or the server's (Paper's own lock). */
    static List<DetailLine> ageLocked(boolean locked) {
        return locked ? List.of(DetailLine.of(AGE_LOCKED)) : List.of();
    }

    private static void add(List<DetailLine> lines, String key, TimedSnapshot s, long gameTime, float tickRate) {
        if (s == null) {
            return;
        }
        TimedSnapshot.Estimate e = s.estimate(gameTime);
        switch (e.kind()) {
            case COUNTING -> lines.add(DetailLine.of(key, TrialChambers.duration(e.remainingTicks(), tickRate)));
            case FROZEN -> lines.add(DetailLine.of(key, DetailLine.of(BlockProgressLines.PAUSED,
                    TrialChambers.duration(e.remainingTicks(), tickRate))));
            case ELAPSED, INCONSISTENT -> {
            }
        }
    }
}
