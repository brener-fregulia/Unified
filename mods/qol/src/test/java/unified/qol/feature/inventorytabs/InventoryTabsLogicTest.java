package unified.qol.feature.inventorytabs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import unified.qol.core.ApplyMode;
import unified.qol.core.ConflictDescriptor;
import unified.qol.core.FeatureCategory;

/** Inventory Tabs' pure rules (inventory-tabs-v1.md §6.2, §7, §8.1, §11, §12). */
class InventoryTabsLogicTest {
    private static final int W = 176;

    // ---- Layout ----

    @Test
    void aRowAboveWhenThereIsRoom() {
        // A single chest at 1080p, GUI scale 2 (960 × 540): topPos 102.
        var p = TabLayout.place(392, 102, W, 392 + W, 5);
        assertEquals(TabLayout.Side.ABOVE, p.getSide());
        assertEquals(102 - TabLayout.TAB, p.getY(), "attached to the container's top edge");
        assertEquals(TabLayout.TAB, p.getHeight());
        assertEquals(392, p.slotX(0));
        assertEquals(392 + TabLayout.STEP, p.slotX(1));
        assertEquals(7, p.getCapacity(), "(176 + 2) / 24");
        assertTrue(p.slotY(0) + p.getHeight() <= 102, "never over the container or its slots");
    }

    @Test
    void everyContainerSizeGetsTheSameHorizontalRow() {
        // Single chest, large chest, Shulker Box and the player inventory at 960 × 540: always above, never a column.
        for (int[] c : new int[][] {{102, 166}, {59, 222}, {102, 166}, {187, 166}}) {
            var p = TabLayout.place(392, c[0], W, 392 + W, 12);
            assertEquals(TabLayout.Side.ABOVE, p.getSide(), "height " + c[1]);
            assertEquals(c[0] - TabLayout.TAB, p.getY());
        }
    }

    @Test
    void anotherWidgetAboveShortensTheRowButNeverMovesIt() {
        // The player inventory: Inventory Search's field starts at left + 81.
        var p = TabLayout.place(392, 187, W, 392 + 81 - TabLayout.GAP, 6);
        assertEquals(TabLayout.Side.ABOVE, p.getSide());
        assertEquals(3, p.getCapacity());
        assertTrue(p.slotX(p.getCapacity() - 1) + TabLayout.TAB <= 392 + 81, "ends before the field");
        assertTrue(TabLayout.paged(6, 3), "6 tabs in 3 slots: Previous, one tab, Next");
        assertEquals(1, TabLayout.perPage(6, 3));
    }

    @Test
    void aShortSpaceAboveUsesCompactTabsAndLessHidesThem() {
        var compact = TabLayout.place(125, 20, W, 125 + W, 4);
        assertEquals(TabLayout.Side.ABOVE, compact.getSide());
        assertEquals(TabLayout.COMPACT, compact.getHeight());
        assertEquals(20 - TabLayout.COMPACT, compact.getY());
        // 1280 × 720 at GUI scale 3 → 426 × 240: a double chest (222 px) has topPos 9: no room, no column either.
        assertEquals(TabLayout.Side.HIDDEN, TabLayout.place(125, 9, W, 125 + W, 4).getSide());
    }

    @Test
    void tooFewSlotsHidesTheTabs() {
        assertEquals(TabLayout.Side.HIDDEN, TabLayout.place(392, 187, W, 392 + 30, 3).getSide(), "one slot");
        assertEquals(TabLayout.Side.HIDDEN, TabLayout.place(392, 187, W, 392 + 48, 5).getSide(),
                "two slots cannot hold Previous, a tab and Next");
        assertEquals(TabLayout.Side.ABOVE, TabLayout.place(392, 187, W, 392 + 48, 2).getSide(), "two tabs fit");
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
