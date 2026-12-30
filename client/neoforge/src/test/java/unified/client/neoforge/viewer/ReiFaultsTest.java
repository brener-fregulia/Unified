package unified.client.neoforge.viewer;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Q-REI: exactly the REI builds whose filter menu ends the game on NeoForge get no Unified input method. */
class ReiFaultsTest {
    @Test
    void onlyTheFaultyBuilds() {
        for (String faulty : List.of("26.2.820", "26.3.825", "26.4.827", "26.4.827+neoforge")) {
            assertTrue(ReiFaults.menuCrashes(faulty), faulty);
        }
        for (String other : List.of("16.0.799", "21.11.816", "26.1.819", "26.3.826", "26.4.8270", "")) {
            assertFalse(ReiFaults.menuCrashes(other), other);
        }
    }
}
