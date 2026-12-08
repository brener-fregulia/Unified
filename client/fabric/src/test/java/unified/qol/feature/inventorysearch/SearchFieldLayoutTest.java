package unified.qol.feature.inventorysearch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import unified.qol.core.gui.GuiLayoutInput;
import unified.qol.core.gui.GuiRect;
import unified.qol.core.gui.GuiSlotState;
import unified.qol.core.gui.InventoryLayoutCoordinator;
import unified.qol.feature.inventorysearch.SearchFieldLayout.Box;
import unified.qol.feature.inventorysearch.SearchFieldLayout.Placement;

/**
 * Search placement through the layout coordinator (MG2–MG3, modular-inventory-gui-v1.md §17–§18) with Minecraft 26.3
 * sizes. Search alone here; with Inventory Tabs in the same snapshot see {@code CombinedInventoryLayoutTest}. Sizes:
 * width 176; heights 166 inventory, 168 chest, 167 Shulker Box, 133 hopper, 222 double chest.
 */
class SearchFieldLayoutTest {
    private static final int W = 176;
    /** The first slot row's border, relative to the container top. */
    private static final int SLOT_TOP = 17;

    private static Box plan(int sw, int sh, int imageHeight, List<GuiRect> obstacles, int titleWidth) {
        int left = (sw - W) / 2;
        int top = (sh - imageHeight) / 2;
        var input = new GuiLayoutInput(sw, sh, left, top, W, obstacles);
        var allocation = InventoryLayoutCoordinator.layout(input, List.of(SearchFieldLayout.CONTRIBUTION))
                .of(SearchFieldLayout.ID);
        Box b = SearchFieldLayout.plan(allocation, left, top, W, obstacles, 8, titleWidth);
        if (b.getPlacement() == Placement.ROW) {
            assertTrue(b.getY() >= 0 && b.getY() + b.getHeight() + 2 <= top, "above the container: " + b);
            assertTrue(b.getX() >= left + 7 && b.getX() + b.getWidth() <= left + W - 7, "within the slot columns");
        } else if (b.getPlacement() == Placement.ICON) {
            assertTrue(b.getY() >= top && b.getY() + b.getHeight() <= top + SLOT_TOP, "title row, above the slots");
            assertTrue(b.getX() >= left + 8 + titleWidth, "after the title");
        }
        for (GuiRect o : obstacles) {
            if (b.getPlacement() != Placement.NONE) {
                assertFalse(new GuiRect(b.getX(), b.getY(), b.getWidth(), b.getHeight()).intersects(o), "covers " + o);
            }
        }
        return b;
    }

    private static Box plan(int sw, int sh, int imageHeight) {
        return plan(sw, sh, imageHeight, List.of(), 40);
    }

    @Test
    void aDedicatedRowAboveEverySupportedContainer() {
        // 1920×1080 at GUI scale 3 (640×360) and the smallest size 427×240 (1280×720 scale 3, 854×480 scale 2).
        for (int[] size : new int[][] {{640, 360}, {427, 240}}) {
            for (int h : new int[] {166, 168, 167, 133}) {
                Box b = plan(size[0], size[1], h);
                int top = (size[1] - h) / 2;
                assertEquals(Placement.ROW, b.getPlacement(), size[1] + "/" + h);
                assertEquals(top - 2 - 12, b.getY(), "directly above the container");
                assertEquals((size[0] - W) / 2 + W - 7, b.getX() + b.getWidth(), "right-aligned with the slots");
                assertEquals(88, b.getWidth());
            }
        }
    }

    @Test
    void doubleChestWithRoomAndAtGuiScale4() {
        assertEquals(Placement.ROW, plan(640, 360, 222).getPlacement()); // topPos 69
        assertEquals(Placement.ROW, plan(480, 270, 222).getPlacement()); // 1920×1080 scale 4, topPos 24
    }

    @Test
    void doubleChestAtTheSmallestSizeCollapsesToTheIconWhenTheTitleRowIsFree() {
        Box b = plan(427, 240, 222); // topPos 9
        assertEquals(Placement.ICON, b.getPlacement());
        assertEquals(GuiSlotState.COLLAPSED, b.getState());
    }

    @Test
    void noIconOverALongTitleOrADetectedWidget() {
        assertEquals(Placement.NONE, plan(427, 240, 222, List.of(), 150).getPlacement(), "long title");
        // A button another mod registered at the right end of the title row (the KI-IS1 shape).
        int left = (427 - W) / 2;
        GuiRect button = new GuiRect(left + W - 20, 9 + 3, 14, 14);
        assertEquals(Placement.NONE, plan(427, 240, 222, List.of(button), 40).getPlacement());
        assertNull(SearchFieldLayout.expanded(left, 9, W, List.of(button)), "no field on request over it either");
        assertNotNull(SearchFieldLayout.expanded(left, 9, W, List.of()));
    }

    @Test
    void aWidgetInTheRowShortensOrCollapsesIt() {
        int left = (640 - W) / 2;
        GuiRect right = new GuiRect(left + W - 30, 96 - 14, 20, 12);
        Box b = plan(640, 360, 168, List.of(right), 40);
        assertEquals(right.getX() - 2, b.getX() + b.getWidth(), "ends before the other widget");
        GuiRect wide = new GuiRect(left + 7, 96 - 14, W - 50, 12);
        assertEquals(Placement.ICON, plan(640, 360, 168, List.of(wide), 40).getPlacement());
    }

    @Test
    void offReservesNothing() {
        var input = new GuiLayoutInput(640, 360, (640 - W) / 2, 96, W, List.of());
        var a = InventoryLayoutCoordinator.layout(input, List.of(SearchFieldLayout.contribution(false)))
                .of(SearchFieldLayout.ID);
        assertEquals(GuiSlotState.HIDDEN, a.getState());
        assertNull(a.getRect());
    }

    @Test
    void deterministic() {
        assertEquals(plan(427, 240, 166), plan(427, 240, 166));
    }
}
