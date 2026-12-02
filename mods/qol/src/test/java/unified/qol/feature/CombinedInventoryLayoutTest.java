package unified.qol.feature;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import unified.qol.core.gui.GuiAllocation;
import unified.qol.core.gui.GuiContribution;
import unified.qol.core.gui.GuiLayout;
import unified.qol.core.gui.GuiLayoutInput;
import unified.qol.core.gui.GuiRect;
import unified.qol.core.gui.GuiSlotState;
import unified.qol.core.gui.InventoryLayoutCoordinator;
import unified.qol.feature.inventorysearch.SearchFieldLayout;
import unified.qol.feature.inventorytabs.TabLayout;

/**
 * MG3 (modular-inventory-gui-v1.md §18): Inventory Tabs and Inventory Search as two independent contributions in one
 * coordinated layout, exactly as {@code InventoryLayouts} builds the shared snapshot. Minecraft 26.3 sizes: width 176;
 * heights 166 inventory, 168 chest, 167 Shulker Box, 222 double chest; `topPos = (height − imageHeight) / 2`.
 */
class CombinedInventoryLayoutTest {
    private static final int W = 176;
    private static final int GAP = InventoryLayoutCoordinator.GAP;
    private static final int TABS = 8;

    private static GuiContribution tabs(boolean visible) {
        return TabLayout.contribution(W, TABS, visible);
    }

    private static GuiContribution search(boolean visible) {
        return SearchFieldLayout.contribution(visible);
    }

    private static GuiLayoutInput screen(int sw, int sh, int imageHeight, GuiRect... obstacles) {
        return new GuiLayoutInput(sw, sh, (sw - W) / 2, (sh - imageHeight) / 2, W, List.of(obstacles));
    }

    private static GuiLayout layout(GuiLayoutInput in, GuiContribution... cs) {
        GuiLayout l = InventoryLayoutCoordinator.layout(in, List.of(cs));
        List<GuiRect> rects = new ArrayList<>();
        for (GuiAllocation a : l.getAllocations()) {
            GuiRect r = a.getRect();
            if (r == null) {
                continue;
            }
            assertTrue(r.getX() >= 0 && r.getY() >= 0 && r.getRight() <= in.getScreenWidth(), "on screen: " + a);
            assertTrue(r.getBottom() + GAP <= in.getContainerTop(), "above the container: " + a);
            assertTrue(r.getX() >= in.getContainerLeft() && r.getRight() <= in.getContainerLeft() + W, "over it: " + a);
            for (GuiRect o : in.getObstacles()) {
                assertFalse(r.intersects(o), a + " covers " + o);
            }
            for (GuiRect other : rects) {
                assertFalse(r.intersects(other), "rows overlap: " + a + " and " + other);
            }
            rects.add(r);
        }
        return l;
    }

    private static GuiAllocation tabsOf(GuiLayout l) {
        return l.of(TabLayout.ID);
    }

    private static GuiAllocation searchOf(GuiLayout l) {
        return l.of(SearchFieldLayout.ID);
    }

    @Test
    void bothActiveTabsAboveSearchAboveTheContainer() {
        // Player inventory, chest, Shulker Box, double chest at 1920×1080 scale 2 and 3 (960×540, 640×360).
        for (int[] size : new int[][] {{960, 540}, {640, 360}}) {
            for (int h : new int[] {166, 168, 167, 222}) {
                GuiLayoutInput in = screen(size[0], size[1], h);
                GuiLayout l = layout(in, tabs(true), search(true));
                GuiRect t = tabsOf(l).getRect();
                GuiRect s = searchOf(l).getRect();
                String what = size[0] + "x" + size[1] + "/" + h;
                assertEquals(GuiSlotState.FULL, tabsOf(l).getState(), what);
                assertEquals(GuiSlotState.FULL, searchOf(l).getState(), what);
                assertEquals(in.getContainerTop() - GAP, s.getBottom(), what + ": Search directly above the container");
                assertEquals(s.getY() - GAP, t.getBottom(), what + ": Tabs directly above Search");
                assertEquals(in.getContainerLeft(), t.getX(), what + ": tabs start at leftPos");
                assertEquals(7, TabLayout.inRow(tabsOf(l), TABS).getCapacity(), what + ": the full container width");
                assertEquals(in.getContainerLeft() + W - 7, s.getRight(), what + ": Search right-aligned to the slots");
                assertEquals(88, s.getWidth());
            }
        }
    }

    @Test
    void tabsOnlyTakeTheRowNearestTheContainer() {
        GuiLayoutInput in = screen(960, 540, 168);
        GuiLayout l = layout(in, tabs(true), search(false));
        assertEquals(GuiSlotState.HIDDEN, searchOf(l).getState());
        assertNull(searchOf(l).getRect(), "Search off reserves nothing");
        assertEquals(in.getContainerTop() - GAP, tabsOf(l).getRect().getBottom(), "no gap left for Search");
    }

    @Test
    void searchOnlyTakesTheRowNearestTheContainer() {
        // Tabs off, the experimental gate OFF, or no other container: the same, nothing reserved for tabs.
        GuiLayoutInput in = screen(960, 540, 166);
        GuiLayout l = layout(in, tabs(false), search(true));
        assertEquals(GuiSlotState.HIDDEN, tabsOf(l).getState());
        assertNull(tabsOf(l).getRect());
        assertEquals(in.getContainerTop() - GAP, searchOf(l).getRect().getBottom());
        assertEquals(searchOf(layout(in, search(true))), searchOf(l), "a hidden contribution changes nothing else");
    }

    @Test
    void neitherActiveLeavesTheVanillaScreen() {
        GuiLayout l = layout(screen(960, 540, 166), tabs(false), search(false));
        for (GuiAllocation a : l.getAllocations()) {
            assertEquals(GuiSlotState.HIDDEN, a.getState());
            assertNull(a.getRect());
        }
    }

    @Test
    void theExperimentalGateTogglesOnlyTheTabsRow() {
        GuiLayoutInput in = screen(960, 540, 168);
        GuiLayout on = layout(in, tabs(true), search(true));
        GuiLayout off = layout(in, tabs(false), search(true));
        assertEquals(searchOf(on).getRect(), searchOf(off).getRect(), "Search stays where it was");
        assertNull(tabsOf(off).getRect());
        assertEquals(on, layout(in, tabs(true), search(true)), "gate ON again: the same layout");
    }

    @Test
    void theSmallestWindowCompactsTheTabs() {
        // 1280×720 at scale 3 or 854×480 at scale 2: 427×240. Inventory topPos 37, chest 36, Shulker Box 36.
        for (int h : new int[] {166, 168, 167}) {
            GuiLayoutInput in = screen(427, 240, h);
            GuiLayout l = layout(in, tabs(true), search(true));
            assertEquals(GuiSlotState.COMPACT, tabsOf(l).getState(), "height " + h);
            assertEquals(TabLayout.COMPACT, TabLayout.inRow(tabsOf(l), TABS).getHeight());
            assertEquals(SearchFieldLayout.HEIGHT, searchOf(l).getRect().getHeight(), "Search's compact is its full");
            assertEquals(searchOf(l).getRect().getY() - GAP, tabsOf(l).getRect().getBottom(), "still Tabs over Search");
        }
    }

    @Test
    void whenBothDoNotFitSearchCollapsesFirst() {
        // Double chest at 1920×1080 scale 4 (480×270, topPos 24): only one 22 px row fits.
        GuiLayoutInput in = screen(480, 270, 222);
        GuiLayout l = layout(in, tabs(true), search(true));
        assertEquals(GuiSlotState.FULL, tabsOf(l).getState());
        assertEquals(in.getContainerTop() - GAP, tabsOf(l).getRect().getBottom(), "Tabs take the row by the container");
        assertEquals(GuiSlotState.COLLAPSED, searchOf(l).getState());
        var box = SearchFieldLayout.plan(searchOf(l), in.getContainerLeft(), in.getContainerTop(), W, List.of(), 8, 40);
        assertEquals(SearchFieldLayout.Placement.ICON, box.getPlacement(), "Search keeps its title-row icon");
        // Without tabs the same screen gives Search its row.
        assertEquals(GuiSlotState.FULL, searchOf(layout(in, tabs(false), search(true))).getState());
    }

    @Test
    void noRoomCollapsesBoth() {
        // Double chest at 427×240 (topPos 9): tabs hidden for this geometry, never moved beside the container.
        GuiLayoutInput in = screen(427, 240, 222);
        GuiLayout l = layout(in, tabs(true), search(true));
        assertEquals(GuiSlotState.COLLAPSED, tabsOf(l).getState());
        assertEquals(TabLayout.Side.HIDDEN, TabLayout.inRow(tabsOf(l), TABS).getSide());
        assertEquals(GuiSlotState.COLLAPSED, searchOf(l).getState());
    }

    @Test
    void obstaclesShortenOnlyTheRowTheyAreIn() {
        GuiLayoutInput clear = screen(960, 540, 168); // left 392, topPos 186: Search 172–184, Tabs 148–170
        int left = clear.getContainerLeft();
        // A registered widget at the right end of the Search row.
        GuiRect inSearch = new GuiRect(left + W - 30, 172, 20, 12);
        GuiLayout a = layout(screen(960, 540, 168, inSearch), tabs(true), search(true));
        assertEquals(inSearch.getX() - GAP, searchOf(a).getRect().getRight(), "Search ends before it");
        assertEquals(7, TabLayout.inRow(tabsOf(a), TABS).getCapacity(), "Tabs untouched");
        // A registered widget at the right of the Tabs row.
        GuiRect inTabs = new GuiRect(left + 100, 150, 20, 12);
        GuiLayout b = layout(screen(960, 540, 168, inTabs), tabs(true), search(true));
        assertEquals(4, TabLayout.inRow(tabsOf(b), TABS).getCapacity(), "(98 + 2) / 24");
        assertEquals(searchOf(layout(clear, tabs(true), search(true))).getRect(), searchOf(b).getRect());
    }

    @Test
    void resizeAndGuiScaleRecalculateTheSameHierarchy() {
        // Chest at GUI scales 2, 3, 4 on 1920×1080 and the 427×240 floor: always Tabs over Search when both fit.
        int[][] sizes = {{960, 540}, {640, 360}, {480, 270}, {427, 240}};
        for (int[] size : sizes) {
            GuiLayout l = layout(screen(size[0], size[1], 168), tabs(true), search(true));
            assertTrue(tabsOf(l).getRect().getBottom() + GAP <= searchOf(l).getRect().getY(), size[0] + "x" + size[1]);
            assertEquals(l, layout(screen(size[0], size[1], 168), tabs(true), search(true)), "recomputed equal");
        }
    }

    @Test
    void deterministicWhateverTheRegistrationOrder() {
        GuiLayoutInput in = screen(640, 360, 222);
        assertEquals(layout(in, tabs(true), search(true)), layout(in, search(true), tabs(true)));
    }

    @Test
    void manyTabsPageInTheAllocatedWidth() {
        GuiLayout l = layout(screen(960, 540, 166), TabLayout.contribution(W, 106, true), search(true));
        var p = TabLayout.inRow(tabsOf(l), 106);
        assertEquals(7, p.getCapacity());
        assertTrue(TabLayout.paged(106, p.getCapacity()));
        assertEquals(5, TabLayout.perPage(106, p.getCapacity()), "Previous, five tabs, Next");
        assertEquals(22, TabLayout.pages(106, p.getCapacity()));
    }
}
