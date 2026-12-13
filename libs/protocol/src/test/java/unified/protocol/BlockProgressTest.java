package unified.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import unified.protocol.capability.BlockProgress;

class BlockProgressTest {
    @Test
    void furnaceCountsOnlyWhileLitAndRevisionIgnoresTheReadingTime() {
        BlockProgress.Furnace active = BlockProgress.furnace(1000, false, 1500, 1600, 50, 200);
        assertTrue(active.lit() && active.cooking());
        assertEquals(150, active.cook().remainingTicks());
        // The same process read 40 ticks later: same end ticks, same revision (NOT_MODIFIED).
        BlockProgress.Furnace later = BlockProgress.furnace(1040, false, 1460, 1600, 90, 200);
        assertEquals(active.revision(), later.revision());
        assertNotEquals(active.encode().length == 0, true);
        // Interrupted (input removed): the timer resets, the revision changes.
        BlockProgress.Furnace interrupted = BlockProgress.furnace(1040, false, 1460, 1600, 0, 200);
        assertFalse(interrupted.cooking());
        assertNotEquals(active.revision(), interrupted.revision());
        // Fuel exhausted: unlit; progress that falls back is not a countdown.
        BlockProgress.Furnace out = BlockProgress.furnace(1100, false, 0, 0, 120, 200);
        assertFalse(out.lit());
        assertFalse(out.cooking());
        // Next item of a cycle: a new end tick, a new revision.
        BlockProgress.Furnace next = BlockProgress.furnace(1200, false, 1300, 1600, 1, 200);
        assertNotEquals(active.revision(), next.revision());
        // Frozen ticking changes the revision.
        assertNotEquals(active.revision(), BlockProgress.furnace(1000, true, 1500, 1600, 50, 200).revision());
        assertEquals(active, BlockProgress.decode(active.encode()));
    }

    @Test
    void aStalledCookIsSentPausedWithAStableRevision() {
        BlockProgress.Furnace stalled = BlockProgress.furnace(1000, false, true, 1500, 1600, 50, 200);
        assertTrue(stalled.cook().frozen(), "the cook snapshot stands still");
        assertFalse(stalled.fuel().frozen(), "the fuel keeps burning");
        // 40 ticks later the timer has not moved: same revision.
        assertEquals(stalled.revision(), BlockProgress.furnace(1040, false, true, 1460, 1600, 50, 200).revision());
        // Unblocked: counting again, a different revision.
        assertNotEquals(stalled.revision(), BlockProgress.furnace(1040, false, false, 1460, 1600, 50, 200).revision());
    }

    @Test
    void brewingHiveComparatorAndLectern() {
        BlockProgress.Brewing idle = BlockProgress.brewing(5, false, 20, 0, 400);
        assertFalse(idle.brewing());
        assertEquals(0, idle.brewTotal());
        BlockProgress.Brewing on = BlockProgress.brewing(5, false, 19, 380, 400);
        assertEquals(380, on.brew().remainingTicks());
        assertEquals(on.revision(), BlockProgress.brewing(25, false, 19, 360, 400).revision());
        assertNotEquals(new BlockProgress.Hive(1, 3).revision(), new BlockProgress.Hive(2, 3).revision());
        assertNotEquals(new BlockProgress.Comparator(3).revision(), new BlockProgress.Comparator(4).revision());
        assertNotEquals(new BlockProgress.Lectern(0, 4).revision(), new BlockProgress.Lectern(1, 4).revision());
        assertFalse(new BlockProgress.Lectern(0, 0).hasBook());
        assertThrows(ProtocolException.class, () -> new BlockProgress.Lectern(4, 4));
        assertThrows(ProtocolException.class, () -> new BlockProgress.Hive(4, 3));
        assertThrows(ProtocolException.class, () -> new BlockProgress.Comparator(16));
        assertNull(idle.brew());
    }
}
