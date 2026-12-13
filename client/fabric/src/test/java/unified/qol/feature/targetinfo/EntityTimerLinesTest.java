package unified.qol.feature.targetinfo;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import unified.protocol.capability.EntityTimers;
import unified.protocol.time.TimedSnapshot;

class EntityTimerLinesTest {
    static TimedSnapshot at(int remaining, boolean frozen) {
        return EntityTimers.at(1000, remaining, frozen);
    }

    @Test
    void countdownsCountLocallyAndElapsedOnesAreOmitted() {
        EntityTimers parent = new EntityTimers(null, at(6000, false), at(600, false), null, at(300, false), -1, false);
        assertEquals(List.of(DetailLine.of(EntityTimerLines.BREED, "5:00"), DetailLine.of(EntityTimerLines.LOVE, "0:30"),
                DetailLine.of(EntityTimerLines.EGG, "0:15")),
                EntityTimerLines.of(parent, EntityTimerLines.Lay.EGG, false, 1000, 20));
        // 35 s later: love and the egg ran out by the client's clock and are omitted until the next answer.
        assertEquals(List.of(DetailLine.of(EntityTimerLines.BREED, "4:25")),
                EntityTimerLines.of(parent, EntityTimerLines.Lay.EGG, false, 1700, 20));
        assertEquals(DetailLine.of(EntityTimerLines.SCUTE, "0:15"),
                EntityTimerLines.of(parent, EntityTimerLines.Lay.SCUTE, false, 1000, 20).get(2));
    }

    @Test
    void ageLockFrozenConversionAndRestocks() {
        EntityTimers baby = new EntityTimers(at(24000, false), null, null, null, null, -1, false);
        assertEquals(List.of(DetailLine.of(EntityTimerLines.GROW_UP, "20:00")),
                EntityTimerLines.of(baby, EntityTimerLines.Lay.NONE, false, 1000, 20));
        assertEquals(List.of(), EntityTimerLines.of(baby, EntityTimerLines.Lay.NONE, true, 1000, 20),
                "synced vanilla lock: never a growing-up time");
        EntityTimers paperLocked = new EntityTimers(at(24000, false), null, null, null, null, -1, true);
        assertEquals(List.of(), EntityTimerLines.of(paperLocked, EntityTimerLines.Lay.NONE, false, 1000, 20));
        EntityTimers frozen = new EntityTimers(null, null, null, at(3600, true), null, -1, false);
        assertEquals(List.of(DetailLine.of(EntityTimerLines.CONVERSION,
                DetailLine.of(BlockProgressLines.PAUSED, "3:00"))),
                EntityTimerLines.of(frozen, EntityTimerLines.Lay.NONE, false, 5000, 20));
        assertEquals(List.of(DetailLine.of(EntityTimerLines.RESTOCKS, 2)), EntityTimerLines.of(
                new EntityTimers(null, null, null, null, null, 2, false), EntityTimerLines.Lay.NONE, false, 0, 20));
        assertEquals(List.of(DetailLine.of(EntityTimerLines.AGE_LOCKED)), EntityTimerLines.ageLocked(true));
    }
}
