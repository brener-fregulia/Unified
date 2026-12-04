package unified.server.paper;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Minecraft's block interaction range check, reproduced from public values (same buffer as Fabric). */
class ReachTest {
    private static final double SURVIVAL = 4.5;

    @Test
    void measuresToTheNearestFaceNotTheCorner() {
        // Eye at x = 0.5; block 0..1 on y, 5 blocks ahead on x (face at x = 5): distance 4.5.
        assertTrue(Reach.withinBlock(0.5, 64.5, 0.5, 5, 64, 0, SURVIVAL));
        assertFalse(Reach.withinBlock(0.5, 64.5, 0.5, 6, 64, 0, SURVIVAL), "face at x = 6: 5.5 is not below 5.5");
    }

    @Test
    void theBufferIsOneBlockAndTheLimitIsStrict() {
        assertTrue(Reach.withinBlock(0.0, 0.5, 0.5, 5, 0, 0, SURVIVAL), "5.0 < 5.5");
        assertFalse(Reach.withinBlock(0.0, 0.5, 0.5, 6, 0, 0, SURVIVAL), "6.0 >= 5.5");
        assertFalse(Reach.withinBlock(0.5, 0.5, 0.5, 4, 4, 4, SURVIVAL), "diagonal: sqrt(3 * 3.5^2) = 6.06");
    }

    @Test
    void insideTheBlockIsZeroAndCreativeReachesFurther() {
        assertTrue(Reach.withinBlock(3.5, 3.5, 3.5, 3, 3, 3, 0));
        assertFalse(Reach.withinBlock(0.0, 0.5, 0.5, 7, 0, 0, SURVIVAL));
        assertTrue(Reach.withinBlock(0.0, 0.5, 0.5, 7, 0, 0, 5.0 + 2.5), "a larger attribute value is honored");
    }
}
