package unified.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import unified.protocol.capability.TrialSpawnerCooldown;
import unified.protocol.time.TimedSnapshot;

class TrialSpawnerCooldownTest {
    @Test
    void remainingTimeIsMeasuredFromTheReadingAndNeverNegative() {
        TrialSpawnerCooldown cooling = TrialSpawnerCooldown.coolingDown(1_000, 37_000, false);
        assertEquals(new TimedSnapshot(TimedSnapshot.Clock.LEVEL_GAME_TIME, 1_000, 36_000, false), cooling.snapshot());
        assertEquals(0, TrialSpawnerCooldown.coolingDown(5_000, 4_000, false).snapshot().remainingTicks());
    }

    @Test
    void roundTripsAndStaysTiny() {
        for (TrialSpawnerCooldown value : new TrialSpawnerCooldown[] {TrialSpawnerCooldown.notCoolingDown(),
                TrialSpawnerCooldown.coolingDown(Long.MAX_VALUE - 1, Long.MAX_VALUE, true),
                TrialSpawnerCooldown.coolingDown(Long.MIN_VALUE, Long.MAX_VALUE, false)}) {
            byte[] bytes = value.encode();
            assertTrue(bytes.length <= 16);
            assertEquals(value, TrialSpawnerCooldown.decode(bytes));
        }
    }

    @Test
    void revisionChangesWithEndTickAndFrozenFlagOnly() {
        assertEquals(TrialSpawnerCooldown.revision(true, 500, false), TrialSpawnerCooldown.revision(true, 500, false));
        assertNotEquals(TrialSpawnerCooldown.revision(true, 500, false), TrialSpawnerCooldown.revision(true, 501, false));
        assertNotEquals(TrialSpawnerCooldown.revision(true, 500, false), TrialSpawnerCooldown.revision(true, 500, true));
        assertEquals(Revision.of(-1), TrialSpawnerCooldown.revision(false, 123, true));
    }

    @Test
    void snapshotPresentExactlyWhenCoolingDown() {
        assertThrows(ProtocolException.class, () -> new TrialSpawnerCooldown(true, null));
        assertThrows(ProtocolException.class, () -> new TrialSpawnerCooldown(false,
                new TimedSnapshot(TimedSnapshot.Clock.LEVEL_GAME_TIME, 0, 1, false)));
    }
}
