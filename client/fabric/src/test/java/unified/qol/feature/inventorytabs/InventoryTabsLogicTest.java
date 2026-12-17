package unified.qol.feature.inventorytabs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import unified.qol.core.gui.GuiLayoutInput;
import unified.qol.core.gui.GuiRect;
import unified.qol.core.gui.GuiSlotState;
import unified.qol.core.gui.InventoryLayoutCoordinator;
import unified.qol.core.ApplyMode;
import unified.qol.core.ConflictDescriptor;
import unified.qol.core.FeatureCategory;

/** Inventory Tabs' pure rules (inventory-tabs-v1.md §6.2, §7, §8.1, §11, §12). */
class InventoryTabsLogicTest {
    private static final int W = 176;

    // ---- Layout ----

    /** Tabs alone in the shared coordinator on a screen of the given size (centered image of the given height). */
    private static TabLayout.Placement alone(int sw, int sh, int imageHeight, int count, GuiRect... obstacles) {
        var input = new GuiLayoutInput(sw, sh, (sw - W) / 2, (sh - imageHeight) / 2, W, List.of(obstacles));
        var a = InventoryLayoutCoordinator.layout(input, List.of(TabLayout.contribution(W, count, true)))
                .of(TabLayout.ID);
        return TabLayout.inRow(a, count);
    }

    @Test
    void aRowAboveWhenThereIsRoom() {
        // A single chest at 1080p, GUI scale 2 (960 × 540): left 392, topPos 186.
        var p = alone(960, 540, 168, 5);
        assertEquals(TabLayout.Side.ABOVE, p.side());
        assertEquals(186 - 2 - TabLayout.TAB, p.y(), "the row the coordinator allocated, 2 px above the container");
        assertEquals(TabLayout.TAB, p.height());
        assertEquals(392, p.slotX(0));
        assertEquals(392 + TabLayout.STEP, p.slotX(1));
        assertEquals(7, p.capacity(), "(176 + 2) / 24");
    }

    @Test
    void theContributionReservesNothingWhenNotVisible() {
        var c = TabLayout.contribution(W, 8, false);
        assertEquals(TabLayout.ID, c.id());
        assertFalse(c.visible());
        var input = new GuiLayoutInput(960, 540, 392, 186, W, List.of());
        var a = InventoryLayoutCoordinator.layout(input, List.of(c)).of(TabLayout.ID);
        assertEquals(GuiSlotState.HIDDEN, a.state());
        assertEquals(TabLayout.Side.HIDDEN, TabLayout.inRow(a, 8).side());
        assertEquals(TabLayout.Side.HIDDEN, TabLayout.inRow(null, 8).side(), "no allocation: hidden");
    }

    @Test
    void theContributionNeedsTheParentAndABoxOrAPagedRow() {
        assertEquals(TabLayout.width(2), TabLayout.contribution(W, 1, true).minWidth(), "the parent and one box");
        assertEquals(TabLayout.width(4), TabLayout.contribution(W, 9, true).minWidth(),
                "the pinned parent, Previous, a box, Next");
        assertEquals(W, TabLayout.contribution(W, 9, true).preferredWidth(), "the container's width");
        assertEquals(TabLayout.TAB, TabLayout.contribution(W, 9, true).preferredHeight());
        assertEquals(TabLayout.COMPACT, TabLayout.contribution(W, 9, true).compactHeight());
    }

    @Test
    void aCompactRowGivesCompactTabsAndACollapsedRowHidesThem() {
        // Tabs alone above a container with 20 px above it: 22 + 2 does not fit, 18 + 2 does.
        var input = new GuiLayoutInput(427, 240, 125, 20, W, List.of());
        var a = InventoryLayoutCoordinator.layout(input, List.of(TabLayout.contribution(W, 4, true))).of(TabLayout.ID);
        var compact = TabLayout.inRow(a, 4);
        assertEquals(GuiSlotState.COMPACT, a.state());
        assertEquals(TabLayout.COMPACT, compact.height());
        assertEquals(20 - 2 - TabLayout.COMPACT, compact.y());
        // 1280 × 720 at GUI scale 3 → 427 × 240: a double chest (222 px) has topPos 9: collapsed, hidden.
        assertEquals(TabLayout.Side.HIDDEN, alone(427, 240, 222, 4).side());
    }

    @Test
    void anObstacleShortensTheRowAndTooFewSlotsHidesIt() {
        // A widget another mod registered at the right of the row on a 960 × 540 chest (topPos 186).
        var p = alone(960, 540, 168, 2, new GuiRect(392 + 80, 186 - 20, 20, 12));
        assertEquals(TabLayout.Side.ABOVE, p.side(), "the parent and two boxes fit unpaged");
        assertEquals(3, p.capacity(), "80 − 2 px left: (78 + 2) / 24");
        assertTrue(p.slotX(2) + TabLayout.TAB <= 392 + 80 - 2, "ends before the widget");
        // Room for 3 slots but 8 boxes: a paged row needs the parent, Previous, a box and Next.
        assertEquals(TabLayout.Side.HIDDEN, alone(960, 540, 168, 8, new GuiRect(392 + 80, 186 - 20, 20, 12)).side());
        // Room for only 1 slot: hidden rather than an unusable bar.
        assertEquals(TabLayout.Side.HIDDEN, alone(960, 540, 168, 5, new GuiRect(392 + 40, 186 - 20, 100, 12)).side());
    }

    @Test
    void manyTabsArePagedWithPreviousAndNext() {
        assertFalse(TabLayout.paged(7, 7));
        assertEquals(1, TabLayout.pages(7, 7));
        assertEquals(7, TabLayout.perPage(7, 7));
        assertEquals(5, TabLayout.perPage(20, 7), "two slots are Previous and Next");
        assertEquals(4, TabLayout.pages(20, 7), "5 + 5 + 5 + 5");
        assertEquals(5, TabLayout.pages(21, 7), "the last page may hold fewer");
    }

    @Test
    void aCapacityChangeKeepsTheSameTabsInViewAndTheActiveTabVisible() {
        // 20 tabs. 7 slots: 5 per page (0-4, 5-9, 10-14, 15-19). 5 slots: 3 per page (0-2, 3-5, ..., 18-19).
        assertEquals(3, TabLayout.repage(-1, 2, 7, 5, 20), "first tab shown was 10: page 3 (9-11)");
        assertEquals(4, TabLayout.repage(13, 2, 7, 5, 20), "the active tab 13 moves the view to its page (12-14)");
        assertEquals(1, TabLayout.repage(-1, 3, 5, 7, 20), "back to 7 slots: tab 9 is on page 1");
        assertEquals(0, TabLayout.repage(2, -1, -1, 7, 20), "no page yet: the active tab's page");
        assertEquals(0, TabLayout.repage(-1, 3, 5, 20, 20), "every tab fits: the only page");
    }

    @Test
    void theRememberedPageStaysWhenItShowsTheActiveTab() {
        // 20 tabs, 5 per page: indexes 0-4, 5-9, 10-14, 15-19.
        assertEquals(2, TabLayout.pageFor(12, 2, 20, 7), "same page kept");
        assertEquals(3, TabLayout.pageFor(17, 2, 20, 7), "moves to the page holding the active tab");
        assertEquals(1, TabLayout.pageFor(-1, 1, 20, 7), "nothing active: the remembered page");
        assertEquals(0, TabLayout.pageFor(-1, 9, 20, 7), "an invalid remembered page: the first");
        assertEquals(0, TabLayout.pageFor(3, -1, 20, 7), "a new session without memory: the active tab's page");
    }

    // ---- Descriptor ----

    @Test
    void oneLiveSwitchOnByDefaultWithoutTheNearbyContainerRules() {
        var d = InventoryTabsSettings.DESCRIPTOR;
        assertEquals("inventory_tabs", d.id());
        assertEquals(FeatureCategory.INVENTORY, d.category());
        assertTrue(d.defaultEnabled());
        assertEquals(ApplyMode.LIVE, d.toggleMode());
        assertTrue(d.settings().isEmpty());
        assertTrue(d.conflicts().isEmpty(), "SA3.1 removed the nearby-container competitor rules");
    }

    @Test
    void besideTheContainerWhenNoRowFitsAbove() {
        // SA3.2: a double chest (222 px tall) at GUI scale 3 in 1280 x 720 (426 x 240) has no band above it.
        var p = TabLayout.beside(125, 9, 222, 54);
        assertEquals(TabLayout.Side.LEFT, p.side());
        assertEquals(125 - TabLayout.GAP - TabLayout.TAB, p.x());
        assertEquals((222 + TabLayout.GAP) / TabLayout.STEP, p.capacity(), "as many tabs as the container is tall");
        assertEquals(p.x(), p.slotX(3), "a column: x is fixed");
        assertEquals(9 + 3 * TabLayout.STEP, p.slotY(3), "a column: y steps down");
        assertTrue(TabLayout.paged(55, p.capacity()), "54 boxes page in the column");
    }

    @Test
    void besideNeedsRoomOnTheLeftAndEnoughHeight() {
        assertEquals(TabLayout.Side.HIDDEN, TabLayout.beside(10, 9, 222, 3).side(), "no room on the left");
        assertEquals(TabLayout.Side.HIDDEN, TabLayout.beside(125, 9, 30, 9).side(), "too short to page");
        assertEquals(TabLayout.Side.LEFT, TabLayout.beside(125, 9, 46, 1).side(), "the parent and one box fit");
    }
}
