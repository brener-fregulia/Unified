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
        assertEquals(TabLayout.Side.ABOVE, p.getSide());
        assertEquals(186 - 2 - TabLayout.TAB, p.getY(), "the row the coordinator allocated, 2 px above the container");
        assertEquals(TabLayout.TAB, p.getHeight());
        assertEquals(392, p.slotX(0));
        assertEquals(392 + TabLayout.STEP, p.slotX(1));
        assertEquals(7, p.getCapacity(), "(176 + 2) / 24");
    }

    @Test
    void theContributionReservesNothingWhenNotVisible() {
        var c = TabLayout.contribution(W, 8, false);
        assertEquals(TabLayout.ID, c.getId());
        assertFalse(c.getVisible());
        var input = new GuiLayoutInput(960, 540, 392, 186, W, List.of());
        var a = InventoryLayoutCoordinator.layout(input, List.of(c)).of(TabLayout.ID);
        assertEquals(GuiSlotState.HIDDEN, a.getState());
        assertEquals(TabLayout.Side.HIDDEN, TabLayout.inRow(a, 8).getSide());
        assertEquals(TabLayout.Side.HIDDEN, TabLayout.inRow(null, 8).getSide(), "no allocation: hidden");
    }

    @Test
    void theContributionNeedsTwoSlotsOrAPagedRow() {
        assertEquals(TabLayout.width(2), TabLayout.contribution(W, 2, true).getMinWidth(), "two tabs fit in two slots");
        assertEquals(TabLayout.width(3), TabLayout.contribution(W, 9, true).getMinWidth(), "Previous, a tab, Next");
        assertEquals(W, TabLayout.contribution(W, 9, true).getPreferredWidth(), "the container's width");
        assertEquals(TabLayout.TAB, TabLayout.contribution(W, 9, true).getPreferredHeight());
        assertEquals(TabLayout.COMPACT, TabLayout.contribution(W, 9, true).getCompactHeight());
    }

    @Test
    void aCompactRowGivesCompactTabsAndACollapsedRowHidesThem() {
        // Tabs alone above a container with 20 px above it: 22 + 2 does not fit, 18 + 2 does.
        var input = new GuiLayoutInput(427, 240, 125, 20, W, List.of());
        var a = InventoryLayoutCoordinator.layout(input, List.of(TabLayout.contribution(W, 4, true))).of(TabLayout.ID);
        var compact = TabLayout.inRow(a, 4);
        assertEquals(GuiSlotState.COMPACT, a.getState());
        assertEquals(TabLayout.COMPACT, compact.getHeight());
        assertEquals(20 - 2 - TabLayout.COMPACT, compact.getY());
        // 1280 × 720 at GUI scale 3 → 427 × 240: a double chest (222 px) has topPos 9: collapsed, hidden.
        assertEquals(TabLayout.Side.HIDDEN, alone(427, 240, 222, 4).getSide());
    }

    @Test
    void anObstacleShortensTheRowAndTooFewSlotsHidesIt() {
        // A widget another mod registered at the right of the row on a 960 × 540 chest (topPos 186).
        var p = alone(960, 540, 168, 8, new GuiRect(392 + 80, 186 - 20, 20, 12));
        assertEquals(TabLayout.Side.ABOVE, p.getSide());
        assertEquals(3, p.getCapacity(), "80 − 2 px left: (78 + 2) / 24");
        assertTrue(p.slotX(2) + TabLayout.TAB <= 392 + 80 - 2, "ends before the widget");
        // Room for only 1 slot: hidden rather than an unusable bar.
        assertEquals(TabLayout.Side.HIDDEN, alone(960, 540, 168, 5, new GuiRect(392 + 40, 186 - 20, 100, 12)).getSide());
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

    // ---- Order ----

    @Test
    void orderIsByWorldPositionWhateverIsOpen() {
        BlockPos a = new BlockPos(-2, 100, 5);
        BlockPos b = new BlockPos(0, 101, -3);
        BlockPos c = new BlockPos(0, 100, 1);
        BlockPos d = new BlockPos(0, 99, 1);
        var sorted = new java.util.ArrayList<>(List.of(c, a, d, b));
        sorted.sort(TabOrder.POSITION);
        assertEquals(List.of(a, b, d, c), sorted, "X, then Z, then Y");
        var again = new java.util.ArrayList<>(List.of(b, c, d, a));
        again.sort(TabOrder.POSITION);
        assertEquals(sorted, again, "independent of discovery order");
        var removed = new java.util.ArrayList<>(List.of(c, a, b));
        removed.sort(TabOrder.POSITION);
        assertEquals(List.of(a, b, c), removed, "a removed container keeps the others' relative order");
    }

    // ---- Pre-checks ----

    @Test
    void everyUnsafeMomentRefusesBeforeAnyPacket() {
        assertNull(Refusal.check(false, true, false, false, false, true), "all clear");
        assertEquals(Refusal.PENDING, Refusal.check(true, true, false, false, false, true));
        assertEquals(Refusal.CURSOR, Refusal.check(false, false, false, false, false, true));
        assertEquals(Refusal.DRAG, Refusal.check(false, true, true, false, false, true));
        assertEquals(Refusal.SNEAK, Refusal.check(false, true, false, true, false, true));
        assertEquals(Refusal.SPECTATOR, Refusal.check(false, true, false, false, true, true));
        assertEquals(Refusal.UNAVAILABLE, Refusal.check(false, true, false, false, false, false));
        assertEquals(Refusal.PENDING, Refusal.check(true, false, true, true, true, false), "pending first");
    }

    // ---- Identity ----

    @Test
    void bothHalvesOfADoubleChestAreOneTab() {
        // Block states need the game's bootstrap; the game test checks real double chests (IT-T1).
        BlockPos a = new BlockPos(0, 100, 2);
        BlockPos b = new BlockPos(1, 100, 2);
        assertEquals(TabDiscovery.canonical(a, b), TabDiscovery.canonical(b, a), "same key from either half");
        assertEquals(a, TabDiscovery.canonical(b, a));
        BlockPos below = new BlockPos(5, 99, -3);
        assertEquals(below, TabDiscovery.canonical(a, below), "y first, as BlockPos orders");
    }

    // ---- Descriptor ----

    @Test
    void oneLiveSwitchOnByDefaultThatYieldsToCompetingTabMods() {
        var d = InventoryTabsSettings.DESCRIPTOR;
        assertEquals("inventory_tabs", d.id());
        assertEquals(FeatureCategory.INVENTORY, d.category());
        assertTrue(d.defaultEnabled());
        assertEquals(ApplyMode.LIVE, d.toggleMode());
        assertTrue(d.settings().isEmpty());
        assertEquals(List.of("inventorytabs", "inventory_tabs"),
                d.conflicts().stream().map(ConflictDescriptor::modId).toList());
        assertFalse(d.conflicts().stream().anyMatch(c -> c.modId().equals("qol_unified")));
    }
}
