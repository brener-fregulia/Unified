package unified.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import unified.protocol.capability.EntityTimers;

class EntityTimersTest {
    static EntityTimers baby(long now, int remaining, boolean frozen) {
        return new EntityTimers(EntityTimers.at(now, remaining, frozen), null, null, null, null, -1, false);
    }

    @Test
    void revisionsIgnoreTheReadingTimeOfAnUnchangedCountdown() {
        assertEquals(baby(1000, 24000, false).revision(), baby(1400, 23600, false).revision());
        assertNotEquals(baby(1000, 24000, false).revision(), baby(1000, 12000, false).revision(), "fed: sooner");
        assertEquals(baby(1000, 500, true).revision(), baby(1400, 500, true).revision(), "frozen: same remaining");
        assertNotEquals(baby(1000, 500, true).revision(), baby(1000, 500, false).revision());
    }

    @Test
    void roundTripAndValidation() {
        EntityTimers all = new EntityTimers(EntityTimers.at(5, 1, false), EntityTimers.at(5, 2, false),
                EntityTimers.at(5, 3, true), EntityTimers.at(5, 4, false), EntityTimers.at(5, 5, false), 255, true);
        assertEquals(all, EntityTimers.decode(all.encode()));
        assertTrue(all.encode().length <= EntityTimers.MAX_BYTES);
        assertTrue(EntityTimers.none().isEmpty());
        assertThrows(ProtocolException.class, () -> new EntityTimers(null, null, null, null, null, 256, false));
        assertThrows(ProtocolException.class, () -> new EntityTimers(null, null, null, null, null, -2, false));
    }
}
