package unified.qol.core.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * MG1 coordinator (modular-inventory-gui-v1.md §2–§5) with Minecraft 26.3 sizes: image width 176; heights 166
 * (inventory), 168 (chest), 167 (Shulker Box), 222 (double chest); `topPos = (height − imageHeight) / 2`.
 */
class InventoryLayoutCoordinatorTest {
    private static final int W = 176;
    private static final int GAP = InventoryLayoutCoordinator.GAP;

    /** Sample contributions shaped like the future consumers (spec §2.1); not the features themselves. */
    private static GuiContribution tabs(boolean visible) {
        return new GuiContribution("inventory_tabs.row", 100, 20, 22, 18, W, 70, GuiAlign.START, visible);
    }

    private static GuiContribution search(boolean visible) {
        return new GuiContribution("inventory_search.field", 200, 10, 12, 12, 88, 50, GuiAlign.END, visible);
    }

    private static final List<GuiContribution> BOTH = List.of(tabs(true), search(true));

    /** A screen of the given GUI-scaled size with a centered image of the given height. */
    private static GuiLayoutInput screen(int width, int height, int imageHeight, GuiRect... obstacles) {
        return new GuiLayoutInput(width, height, (width - W) / 2, (height - imageHeight) / 2, W, List.of(obstacles));
    }

    private static GuiLayout layout(GuiLayoutInput in, List<GuiContribution> cs) {
        GuiLayout l = InventoryLayoutCoordinator.layout(in, cs);
        assertSafe(in, l);
        return l;
    }

    /** Never overlapping, never outside the screen, never over the container or an obstacle. */
    private static void assertSafe(GuiLayoutInput in, GuiLayout l) {
        GuiRect container = new GuiRect(in.containerLeft(), in.containerTop(), in.containerWidth(), 1);
        List<GuiRect> rects = new ArrayList<>();
        for (GuiAllocation a : l.allocations()) {
            if (a.rect() == null) {
                continue;
            }
            GuiRect r = a.rect();
            assertTrue(r.x() >= 0 && r.y() >= 0 && r.right() <= in.screenWidth()
                    && r.bottom() <= in.screenHeight(), "inside the screen: " + a);
            assertTrue(r.bottom() + GAP <= in.containerTop(), "above the container: " + a);
            assertFalse(r.intersects(container));
            for (GuiRect o : in.obstacles()) {
                assertFalse(r.intersects(o), a + " covers " + o);
            }
            for (GuiRect other : rects) {
                assertFalse(r.intersects(other), "overlap: " + a);
            }
            rects.add(r);
        }
    }

    // ---- Ordering and stacking ----

    @Test
    void tabsAboveSearchAboveTheContainer() {
        // Player inventory, 1920×1080 at GUI scale 3 (640×360): topPos 97.
        GuiLayoutInput in = screen(640, 360, 166);
        GuiLayout l = layout(in, BOTH);
        GuiRect s = l.of("inventory_search.field").rect();
        GuiRect t = l.of("inventory_tabs.row").rect();
        assertEquals(97 - GAP, s.bottom(), "Search sits directly above the container");
        assertEquals(s.y() - GAP, t.bottom(), "Tabs sit above Search");
        assertEquals(GuiSlotState.FULL, l.of("inventory_tabs.row").state());
        assertEquals(22, t.height());
        assertEquals(new GuiRect(232, t.y(), W, 22), t, "Tabs get the container's full width");
        assertEquals(232 + W - 88, s.x(), "Search is end-aligned at its preferred width");
    }

    @Test
    void listOrderDoesNotMatterAndOutputIsDeterministic() {
        GuiLayoutInput in = screen(427, 240, 168);
        List<GuiContribution> reversed = new ArrayList<>(BOTH);
        Collections.reverse(reversed);
        GuiLayout a = layout(in, BOTH);
        assertEquals(a, layout(in, reversed));
        assertEquals(a, layout(in, BOTH));
        assertEquals(List.of("inventory_tabs.row", "inventory_search.field"),
                a.allocations().stream().map(GuiAllocation::id).toList(), "allocations in order");
    }

    @Test
    void equalOrderIsBrokenByStableId() {
        var a = new GuiContribution("b.row", 100, 1, 10, 10, 50, 50, GuiAlign.START, true);
        var b = new GuiContribution("a.row", 100, 1, 10, 10, 50, 50, GuiAlign.START, true);
        GuiLayout l = layout(screen(640, 360, 166), List.of(a, b));
        assertTrue(l.of("a.row").rect().y() < l.of("b.row").rect().y(), "a.row first, so higher");
    }

    @Test
    void threeContributionsStack() {
        var extra = new GuiContribution("future.row", 300, 5, 10, 10, 60, 40, GuiAlign.START, true);
        GuiLayout l = layout(screen(640, 360, 166), List.of(extra, tabs(true), search(true)));
        assertEquals(97 - GAP, l.of("future.row").rect().bottom());
        assertTrue(l.of("inventory_tabs.row").rect().bottom()
                < l.of("inventory_search.field").rect().y());
    }

    // ---- Optional and absent ----

    @Test
    void noSpaceIsReservedForHiddenOrAbsentContributions() {
        GuiLayoutInput in = screen(640, 360, 168);
        GuiLayout hidden = layout(in, List.of(tabs(true), search(false)));
        GuiLayout absent = layout(in, List.of(tabs(true)));
        assertEquals(GuiSlotState.HIDDEN, hidden.of("inventory_search.field").state());
        assertNull(hidden.of("inventory_search.field").rect());
        assertEquals(96 - GAP, hidden.of("inventory_tabs.row").rect().bottom(), "tabs move down to the container");
        assertEquals(absent.of("inventory_tabs.row"), hidden.of("inventory_tabs.row"));
        assertNull(absent.of("inventory_search.field"));
        assertTrue(layout(in, List.of()).allocations().isEmpty());
    }

    // ---- Full, compact, insufficient height ----

    @Test
    void compactAtTheSmallestWindow() {
        // 1280×720 at GUI scale 3, or 854×480 at scale 2 (the narrow window): 427×240.
        for (int imageHeight : new int[] {166, 167, 168}) { // inventory 37, Shulker Box and chest 36
            GuiLayout l = layout(screen(427, 240, imageHeight), BOTH);
            assertEquals(GuiSlotState.COMPACT, l.of("inventory_tabs.row").state(), "h " + imageHeight);
            assertEquals(GuiSlotState.COMPACT, l.of("inventory_search.field").state());
            assertEquals(18, l.of("inventory_tabs.row").rect().height());
        }
    }

    @Test
    void fullStackNeeds38Pixels() {
        GuiLayoutInput at38 = new GuiLayoutInput(427, 240, 125, 38, W, List.of());
        GuiLayoutInput at37 = new GuiLayoutInput(427, 240, 125, 37, W, List.of());
        GuiLayoutInput at34 = new GuiLayoutInput(427, 240, 125, 34, W, List.of());
        GuiLayoutInput at33 = new GuiLayoutInput(427, 240, 125, 33, W, List.of());
        assertEquals(GuiSlotState.FULL, layout(at38, BOTH).of("inventory_tabs.row").state());
        assertEquals(0, layout(at38, BOTH).of("inventory_tabs.row").rect().y(), "touches the screen top");
        assertEquals(GuiSlotState.COMPACT, layout(at37, BOTH).of("inventory_tabs.row").state());
        assertEquals(GuiSlotState.COMPACT, layout(at34, BOTH).of("inventory_tabs.row").state());
        // 33: the lower-priority Search collapses; Tabs alone take the band at full size.
        GuiLayout l = layout(at33, BOTH);
        assertEquals(GuiSlotState.COLLAPSED, l.of("inventory_search.field").state());
        assertEquals(GuiSlotState.FULL, l.of("inventory_tabs.row").state());
        assertEquals(33 - GAP, l.of("inventory_tabs.row").rect().bottom());
    }

    @Test
    void doubleChestAtGuiScale4KeepsTabsOnly() {
        // 1920×1080 at GUI scale 4 (480×270): topPos 24.
        GuiLayout l = layout(screen(480, 270, 222), BOTH);
        assertEquals(GuiSlotState.FULL, l.of("inventory_tabs.row").state());
        assertEquals(new GuiRect(152, 0, W, 22), l.of("inventory_tabs.row").rect());
        assertEquals(GuiSlotState.COLLAPSED, l.of("inventory_search.field").state());
    }

    @Test
    void doubleChestAtTheSmallestWindowPlacesNothing() {
        // 427×240: topPos 9. The container is not moved (spec §4); every row collapses.
        GuiLayout l = layout(screen(427, 240, 222), BOTH);
        assertEquals(GuiSlotState.COLLAPSED, l.of("inventory_tabs.row").state());
        assertEquals(GuiSlotState.COLLAPSED, l.of("inventory_search.field").state());
    }

    @Test
    void doubleChestWithRoomGetsTheFullStack() {
        // 1920×1080 at GUI scale 3: topPos 69.
        GuiLayout l = layout(screen(640, 360, 222), BOTH);
        assertEquals(GuiSlotState.FULL, l.of("inventory_tabs.row").state());
        assertEquals(GuiSlotState.FULL, l.of("inventory_search.field").state());
    }

    // ---- Width, obstacles, clipping ----

    @Test
    void anObstacleShortensTheRowFromItsSide() {
        // Another mod's button at the right end of the band above a chest.
        GuiRect button = new GuiRect(232 + W - 20, 96 - 16, 20, 14);
        GuiLayoutInput in = screen(640, 360, 168, button);
        GuiRect s = layout(in, BOTH).of("inventory_search.field").rect();
        assertEquals(button.x() - GAP, s.right(), "search ends before the button");
        assertEquals(88, s.width());
    }

    @Test
    void tooNarrowCollapsesOnlyThatRow() {
        // A wide obstacle leaves 40 px in Search's row: under its 50 px minimum.
        GuiRect wide = new GuiRect(232, 96 - 14, W - 40, 12);
        GuiLayout l = layout(screen(640, 360, 168, wide), BOTH);
        assertEquals(GuiSlotState.COLLAPSED, l.of("inventory_search.field").state());
        // Tabs then move down into the same band, are too narrow there as well, and collapse rather than overlap.
        assertEquals(GuiSlotState.COLLAPSED, l.of("inventory_tabs.row").state());
    }

    @Test
    void narrowWindowClipsToTheScreen() {
        // A container wider than the screen (a modded image): rows never leave the screen.
        GuiLayoutInput in = new GuiLayoutInput(160, 240, -8, 37, W, List.of());
        GuiRect t = layout(in, BOTH).of("inventory_tabs.row").rect();
        assertEquals(0, t.x());
        assertEquals(160, t.right());
    }

    // ---- Resize ----

    @Test
    void recalculatesFromScratchAfterAResize() {
        GuiLayout small = layout(screen(427, 240, 166), BOTH);
        GuiLayout big = layout(screen(640, 360, 166), BOTH);
        assertEquals(GuiSlotState.COMPACT, small.of("inventory_tabs.row").state());
        assertEquals(GuiSlotState.FULL, big.of("inventory_tabs.row").state());
        assertEquals(small, layout(screen(427, 240, 166), BOTH), "back to the first size, same layout");
    }

    // ---- Contract ----

    @Test
    void idsAreStableAndUnique() {
        assertThrows(IllegalArgumentException.class,
                () -> new GuiContribution("Inventory Tabs", 1, 1, 10, 10, 10, 10, GuiAlign.START, true));
        assertThrows(IllegalArgumentException.class,
                () -> InventoryLayoutCoordinator.layout(screen(640, 360, 166), List.of(tabs(true), tabs(false))));
        assertThrows(IllegalArgumentException.class,
                () -> new GuiContribution("x", 1, 1, 10, 12, 10, 10, GuiAlign.START, true), "compact > full");
        assertThrows(IllegalArgumentException.class,
                () -> new GuiContribution("x", 1, 1, 10, 10, 10, 10, GuiAlign.START, true, -1), "negative inset");
    }

    @Test
    void anInsetNarrowsOnlyItsOwnRow() {
        GuiLayoutInput in = screen(640, 360, 168);
        var inset = new GuiContribution("inventory_search.field", 200, 10, 12, 12, 88, 50, GuiAlign.END, true, 7);
        GuiLayout l = layout(in, List.of(tabs(true), inset));
        assertEquals(in.containerLeft() + W - 7, l.of("inventory_search.field").rect().right());
        assertEquals(in.containerLeft(), l.of("inventory_tabs.row").rect().x(), "full width for the other");
    }
}
