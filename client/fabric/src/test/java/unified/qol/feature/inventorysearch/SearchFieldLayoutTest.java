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
        if (b.placement() == Placement.ROW) {
            assertTrue(b.y() >= 0 && b.y() + b.height() + 2 <= top, "above the container: " + b);
            assertTrue(b.x() >= left + 7 && b.x() + b.width() <= left + W - 7, "within the slot columns");
        } else if (b.placement() == Placement.ICON) {
            assertTrue(b.y() >= top && b.y() + b.height() <= top + SLOT_TOP, "title row, above the slots");
            assertTrue(b.x() >= left + 8 + titleWidth, "after the title");
        }
        for (GuiRect o : obstacles) {
            if (b.placement() != Placement.NONE) {
                assertFalse(new GuiRect(b.x(), b.y(), b.width(), b.height()).intersects(o), "covers " + o);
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
                assertEquals(Placement.ROW, b.placement(), size[1] + "/" + h);
                assertEquals(top - 2 - 12, b.y(), "directly above the container");
                assertEquals((size[0] - W) / 2 + W - 7, b.x() + b.width(), "right-aligned with the slots");
                assertEquals(W - 14, b.width(), "US2.1: all the slot columns, room for minecraft:diamond_pickaxe");
            }
        }
    }

    @Test
    void doubleChestWithRoomAndAtGuiScale4() {
        assertEquals(Placement.ROW, plan(640, 360, 222).placement()); // topPos 69
        assertEquals(Placement.ROW, plan(480, 270, 222).placement()); // 1920×1080 scale 4, topPos 24
    }

    @Test
    void doubleChestAtTheSmallestSizeCollapsesToTheIconWhenTheTitleRowIsFree() {
        Box b = plan(427, 240, 222); // topPos 9
        assertEquals(Placement.ICON, b.placement());
        assertEquals(GuiSlotState.COLLAPSED, b.state());
    }

    @Test
    void noIconOverALongTitleOrADetectedWidget() {
        assertEquals(Placement.NONE, plan(427, 240, 222, List.of(), 150).placement(), "long title");
        // A button another mod registered at the right end of the title row (the KI-IS1 shape).
        int left = (427 - W) / 2;
        GuiRect button = new GuiRect(left + W - 20, 9 + 3, 14, 14);
        assertEquals(Placement.NONE, plan(427, 240, 222, List.of(button), 40).placement());
        assertNull(SearchFieldLayout.expanded(left, 9, W, List.of(button), 8, 40), "no field on request over it either");
        assertNotNull(SearchFieldLayout.expanded(left, 9, W, List.of(), 8, 40));
    }

    @Test
    void aWidgetInTheRowShortensOrCollapsesIt() {
        int left = (640 - W) / 2;
        GuiRect right = new GuiRect(left + W - 30, 96 - 14, 20, 12);
        Box b = plan(640, 360, 168, List.of(right), 40);
        assertEquals(right.x() - 2, b.x() + b.width(), "ends before the other widget");
        GuiRect wide = new GuiRect(left + 7, 96 - 14, W - 50, 12);
        assertEquals(Placement.ICON, plan(640, 360, 168, List.of(wide), 40).placement());
    }

    @Test
    void offReservesNothing() {
        var input = new GuiLayoutInput(640, 360, (640 - W) / 2, 96, W, List.of());
        var a = InventoryLayoutCoordinator.layout(input, List.of(SearchFieldLayout.contribution(false)))
                .of(SearchFieldLayout.ID);
        assertEquals(GuiSlotState.HIDDEN, a.state());
        assertNull(a.rect());
    }

    @Test
    void deterministic() {
        assertEquals(plan(427, 240, 166), plan(427, 240, 166));
    }

    /** US2.1: the field opened on request takes the width beside the title, never less than the former 88 px. */
    @Test
    void expandedFieldAdaptsToTheTitle() {
        int left = (427 - W) / 2;
        GuiRect shortTitle = SearchFieldLayout.expanded(left, 9, W, List.of(), 8, 58); // "Large Chest"
        assertEquals(left + W - 7, shortTitle.right(), "right-aligned with the slots");
        assertEquals(W - 7 - (8 + 58 + 4), shortTitle.width(), "from the title's end (plus the gap) to the slots");
        GuiRect longTitle = SearchFieldLayout.expanded(left, 9, W, List.of(), 8, 150);
        assertEquals(88, longTitle.width(), "a long title: the former width, as before");
        GuiRect noTitle = SearchFieldLayout.expanded(left, 9, W, List.of(), 8, 0);
        assertEquals(88, noTitle.width(), "player inventory: unchanged");
        GuiRect tinyTitle = SearchFieldLayout.expanded(left, 9, W, List.of(), 8, 1);
        assertTrue(tinyTitle.x() >= left + 7, "never wider than the slot columns");
    }

    @Test
    void aShortenedRowStillScrollsItsText() {
        // A widget in the row leaves the minimum: the field is placed, and the edit box scrolls longer text.
        int left = (640 - W) / 2;
        GuiRect obstacle = new GuiRect(left + 7, 96 - 14, W - 14 - 50 - 2, 12);
        Box b = plan(640, 360, 168, List.of(obstacle), 40);
        assertEquals(Placement.ROW, b.placement());
        assertEquals(50, b.width());
    }
}
