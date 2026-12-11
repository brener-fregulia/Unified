package unified.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import unified.settings.ui.ButtonPlacement;
import unified.settings.ui.Rect;

class ButtonPlacementTest {
    /**
     * Vanilla 26.3 OptionsScreen as its layout arranges it: a 61 px header (title, 8 px, then the FOV slider and the
     * Online button, 150 px each, 8 px apart), a two-column grid of 150 px buttons with 4 px horizontal and bottom
     * padding placed at min(header + 30, height - footer - grid height), and a 200 px Done button centered in a 33 px
     * footer. Widgets in the order the screen adds them.
     */
    private record Options(int width, int height, Rect done, List<Rect> widgets, Rect firstGridButton) {
    }

    private static Options vanilla(int width, int height) {
        List<Rect> widgets = new ArrayList<>();
        widgets.add(new Rect((width - 40) / 2, 12, 40, 9)); // title
        int top = (width - 308) / 2;
        widgets.add(new Rect(top, 29, 150, 20)); // FOV
        widgets.add(new Rect(top + 158, 29, 150, 20)); // Online
        int gridX = (width - 316) / 2;
        int gridY = Math.min(61 + 30, height - 33 - 5 * 24);
        for (int row = 0; row < 5; row++) {
            widgets.add(new Rect(gridX + 4, gridY + row * 24, 150, 20));
            widgets.add(new Rect(gridX + 162, gridY + row * 24, 150, 20));
        }
        Rect done = new Rect((width - 200) / 2, height - 33 + 6, 200, 20);
        widgets.add(done);
        return new Options(width, height, done, widgets, widgets.get(3));
    }

    /** GUI size of a window at a GUI scale, as Minecraft rounds it (up). */
    private static int[] gui(int windowWidth, int windowHeight, int scale) {
        return new int[] {(windowWidth + scale - 1) / scale, (windowHeight + scale - 1) / scale};
    }

    private static boolean overlapsAny(List<Rect> occupied, Rect spot) {
        return occupied.stream().anyMatch(r -> r.intersects(spot));
    }

    @Test
    void centeredBetweenTheTopControlsAndTheGridAtEverySizeAndScale() {
        int[][] windows = {{1920, 1080}, {3440, 1440}, {2560, 1080}, {1280, 720}, {854, 480}, {640, 480}};
        int checked = 0;
        for (int[] window : windows) {
            for (int scale = 1; scale <= 6; scale++) {
                int[] size = gui(window[0], window[1], scale);
                if (size[0] < 320 || size[1] < 240) {
                    continue; // Minecraft never picks a GUI scale this large for the window
                }
                Options o = vanilla(size[0], size[1]);
                String where = window[0] + "x" + window[1] + " scale " + scale;
                Rect spot = ButtonPlacement.betweenRows(o.width(), o.height(), o.done(), o.widgets(), 110, 20);
                assertNotNull(spot, where);
                // As wide as both columns, aligned with them, so centered on the screen.
                assertEquals(o.firstGridButton().x(), spot.x(), where);
                assertEquals(308, spot.width(), where);
                assertTrue(Math.abs((spot.x() + spot.right()) - o.width()) <= 1, "centered at " + where);
                // Between the FOV/Online row (bottom 49) and the first grid row, with room above and below.
                assertTrue(spot.y() >= 49 + 4 && spot.bottom() <= o.firstGridButton().y() - 4, where);
                int above = spot.y() - 49;
                int below = o.firstGridButton().y() - spot.bottom();
                assertTrue(Math.abs(above - below) <= 1, "vertically centered at " + where);
                assertTrue(!overlapsAny(o.widgets(), spot), "no overlap at " + where);
                assertTrue(spot.x() >= 0 && spot.right() <= o.width() && spot.bottom() <= o.height(), where);
                // Tab reaches it after the top controls and before the grid.
                assertEquals(3, ButtonPlacement.tabIndex(o.widgets(), spot), where);
                checked++;
            }
        }
        assertTrue(checked >= 15, "sizes checked: " + checked);
    }

    @Test
    void theSmallestScreenStillFitsBetweenTheRows() {
        Options o = vanilla(320, 240);
        Rect spot = ButtonPlacement.betweenRows(320, 240, o.done(), o.widgets(), 110, 20);
        assertNotNull(spot);
        assertEquals(new Rect(6, 58, 308, 20), spot);
    }

    @Test
    void fallsBackWhenTheBandIsTakenOrTooNarrow() {
        Options o = vanilla(480, 270);
        // Another mod's widget in the band.
        List<Rect> crowded = new ArrayList<>(o.widgets());
        crowded.add(new Rect(10, 60, 20, 20));
        assertNull(ButtonPlacement.betweenRows(480, 270, o.done(), crowded, 110, 20));
        // A label wider than both columns (a long translation).
        assertNull(ButtonPlacement.betweenRows(480, 270, o.done(), o.widgets(), 320, 20));
        // No grid below the top controls: Done alone never counts as the row below.
        List<Rect> headerOnly = List.of(o.widgets().get(0), o.widgets().get(1), o.widgets().get(2), o.done());
        assertNull(ButtonPlacement.betweenRows(480, 270, o.done(), headerOnly, 110, 20));
        // Rows too close together.
        List<Rect> tight = List.of(new Rect(0, 0, 100, 20), new Rect(0, 40, 100, 20));
        assertNull(ButtonPlacement.betweenRows(480, 270, null, tight, 50, 20));
    }

    @Test
    void fallbackBesideTheDoneButtonWhenThereIsRoom() {
        int[][] sizes = {{854 / 2, 480 / 2}, {1280 / 2, 720 / 2}, {1920 / 4, 1080 / 4}, {2560 / 2, 1080 / 2}};
        for (int[] size : sizes) {
            int w = size[0];
            int h = size[1];
            Options o = vanilla(w, h);
            Rect spot = ButtonPlacement.choose(w, h, o.done(), null, o.widgets(), 100, 20);
            assertNotNull(spot);
            assertEquals(o.done().y(), spot.y(), "footer row at " + w + "x" + h);
            assertTrue(!overlapsAny(o.widgets(), spot), "no overlap at " + w + "x" + h);
            assertTrue(spot.x() >= 0 && spot.right() <= w);
            assertEquals(o.widgets().size() - 1 + (spot.x() > o.done().x() ? 1 : 0),
                    ButtonPlacement.tabIndex(o.widgets(), spot), "Tab beside Done");
        }
    }

    @Test
    void fallbackInTheHeaderWhenTheFooterIsTooNarrow() {
        Rect done = new Rect(60, 213, 200, 20);
        Rect title = new Rect(140, 12, 40, 9);
        Rect grid = new Rect(5, 40, 310, 160);
        List<Rect> occupied = List.of(done, title, grid);
        Rect spot = ButtonPlacement.choose(320, 240, done, title, occupied, 100, 20);
        assertNotNull(spot);
        assertTrue(spot.y() < 33, "header band");
        assertTrue(!overlapsAny(occupied, spot));
    }

    @Test
    void nothingRatherThanAnOverlap() {
        List<Rect> full = List.of(new Rect(0, 0, 200, 200));
        assertNull(ButtonPlacement.choose(200, 200, null, null, full, 100, 20));
        assertNull(ButtonPlacement.betweenRows(200, 200, null, full, 100, 20));
    }
}
