package unified.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import unified.settings.ui.ButtonPlacement;
import unified.settings.ui.Rect;

class ButtonPlacementTest {
    /** Vanilla Options: a 200 px Done button centered in a 33 px footer; the grid in between. */
    private record Options(Rect done, Rect title, List<Rect> occupied) {
    }

    private static Options options(int width, int height) {
        Rect done = new Rect((width - 200) / 2, height - 27, 200, 20);
        Rect title = new Rect((width - 40) / 2, 12, 40, 9);
        Rect grid = new Rect((width - 310) / 2, 40, 310, height - 80);
        return new Options(done, title, List.of(done, title, grid));
    }

    private static boolean overlapsAny(List<Rect> occupied, Rect spot) {
        return occupied.stream().anyMatch(r -> r.intersects(spot));
    }

    @Test
    void besideTheDoneButtonWhenThereIsRoom() {
        int[][] sizes = {{854 / 2, 480 / 2}, {1280 / 2, 720 / 2}, {1920 / 4, 1080 / 4}, {2560 / 2, 1080 / 2}};
        for (int[] size : sizes) {
            int w = size[0];
            int h = size[1];
            Options o = options(w, h);
            Rect spot = ButtonPlacement.choose(w, h, o.done(), o.title(), o.occupied(), 100, 20);
            assertNotNull(spot);
            assertEquals(o.done().y(), spot.y(), "footer row at " + w + "x" + h);
            assertTrue(!overlapsAny(o.occupied(), spot), "no overlap at " + w + "x" + h);
            assertTrue(spot.x() >= 0 && spot.right() <= w);
        }
    }

    @Test
    void theHeaderWhenTheFooterIsTooNarrow() {
        Options o = options(320, 240);
        Rect spot = ButtonPlacement.choose(320, 240, o.done(), o.title(), o.occupied(), 100, 20);
        assertNotNull(spot);
        assertTrue(spot.y() < 33, "header band");
        assertTrue(!overlapsAny(o.occupied(), spot));
    }

    @Test
    void nothingRatherThanAnOverlap() {
        List<Rect> full = List.of(new Rect(0, 0, 200, 200));
        assertNull(ButtonPlacement.choose(200, 200, null, null, full, 100, 20));
    }
}
