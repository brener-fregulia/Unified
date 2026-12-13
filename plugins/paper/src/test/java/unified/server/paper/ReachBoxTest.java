package unified.server.paper;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ReachBoxTest {
    @Test
    void measuresToTheNearestFaceWithTheVanillaBuffer() {
        // A 1×1×1 box at the origin, eye 3 + 1 buffer away along x.
        assertTrue(Reach.withinBox(3.9, 0.5, 0.5, -1, 0, 0, 0, 1, 1, 3));
        assertFalse(Reach.withinBox(5.1, 0.5, 0.5, -1, 0, 0, 0, 1, 1, 3));
        assertTrue(Reach.withinBox(-0.5, 0.5, 0.5, -1, 0, 0, 0, 1, 1, 0), "inside the box");
    }
}
