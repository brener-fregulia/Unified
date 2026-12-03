package unified.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import unified.protocol.time.TimedSnapshot;
import unified.protocol.time.TimedSnapshot.Clock;
import unified.protocol.time.TimedSnapshot.Estimate;
import unified.protocol.time.TimedSnapshot.Estimate.Kind;

class TimedSnapshotTest {
    final TimedSnapshot cooldown = new TimedSnapshot(Clock.LEVEL_GAME_TIME, 1_000, 600, false);

    @Test
    void countsDownWithTheClientsCopyOfTheSameClock() {
        assertEquals(new Estimate(Kind.COUNTING, 600), cooldown.estimate(1_000));
        assertEquals(new Estimate(Kind.COUNTING, 100), cooldown.estimate(1_500));
        assertEquals(new Estimate(Kind.ELAPSED, 0), cooldown.estimate(1_600));
        assertEquals(new Estimate(Kind.ELAPSED, 0), cooldown.estimate(9_999));
    }

    @Test
    void aClientSlightlyBehindTheServerSeesNoTimeElapsed() {
        assertEquals(new Estimate(Kind.COUNTING, 600), cooldown.estimate(1_000 - TimedSnapshot.BEHIND_TOLERANCE_TICKS));
    }

    @Test
    void aClockFarBehindTheReferenceIsInconsistent() {
        assertEquals(new Estimate(Kind.INCONSISTENT, 0),
                cooldown.estimate(1_000 - TimedSnapshot.BEHIND_TOLERANCE_TICKS - 1));
    }

    @Test
    void aFrozenReadingIsShownAsIsAndNotExtrapolated() {
        TimedSnapshot frozen = new TimedSnapshot(Clock.LEVEL_GAME_TIME, 1_000, 600, true);
        assertEquals(new Estimate(Kind.FROZEN, 600), frozen.estimate(5_000));
    }

    @Test
    void negativeRemainingTimeIsInvalid() {
        assertThrows(ProtocolException.class, () -> new TimedSnapshot(Clock.LEVEL_GAME_TIME, 0, -1, false));
    }
}
