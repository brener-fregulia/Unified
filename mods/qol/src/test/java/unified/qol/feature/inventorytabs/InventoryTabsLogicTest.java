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
    void aRowAboveWhenThereIsRoomAndItFitsEveryTab() {
        // A single chest at 1080p, GUI scale 2 (960 × 540): topPos 102.
        var p = TabLayout.place(960, 540, 392, 102, W, 166, 392 + W, false, 5);
        assertEquals(TabLayout.Side.ABOVE, p.getSide());
        assertEquals(102 - TabLayout.TAB, p.getY(), "attached to the container's top edge");
        assertEquals(392, p.slotX(0));
        assertEquals(392 + TabLayout.STEP, p.slotX(1));
        assertEquals(7, p.getCapacity(), "(176 + 2) / 24");
        assertTrue(p.slotY(0) + TabLayout.TAB <= 102, "never over the container or its slots");
    }

    @Test
    void anotherWidgetAboveShortensTheRow() {
        // The player inventory: Inventory Search's field starts at left + 81.
        var p = TabLayout.place(960, 540, 392, 187, W, 166, 392 + 81 - TabLayout.GAP, false, 3);
        assertEquals(TabLayout.Side.ABOVE, p.getSide());
        assertEquals(3, p.getCapacity());
        assertTrue(p.slotX(p.getCapacity() - 1) + TabLayout.TAB <= 392 + 81, "ends before the field");
    }

    @Test
    void aShortRowMovesToTheSideThatShowsMore() {
        var p = TabLayout.place(960, 540, 392, 187, W, 166, 392 + 79, false, 6);
        assertEquals(TabLayout.Side.LEFT, p.getSide(), "3 above < 6 on the side");
        assertEquals(392 - TabLayout.TAB - 1, p.getX());
        assertEquals(187, p.getY());
    }

    @Test
    void aDoubleChestAtSmallHeightsUsesASideColumn() {
        // 1280 × 720 at GUI scale 3 → 426 × 240: a double chest (222 px) has topPos 9.
        var p = TabLayout.place(426, 240, 125, 9, W, 222, 125 + W, false, 4);
        assertEquals(TabLayout.Side.LEFT, p.getSide());
        assertEquals(9, p.getCapacity(), "(222 + 2) / 24, clipped to the screen");
        var withBook = TabLayout.place(426, 240, 125, 9, W, 222, 125 + W, true, 4);
        assertEquals(TabLayout.Side.RIGHT, withBook.getSide(), "the recipe book takes the left side");
        assertEquals(125 + W + 1, withBook.getX());
    }

    @Test
    void noRoomAnywhereHidesTheTabs() {
        var p = TabLayout.place(W + 10, 230, 5, 4, W, 222, 5 + W, false, 3);
        assertEquals(TabLayout.Side.HIDDEN, p.getSide());
        assertEquals(0, p.getCapacity());
    }

    @Test
    void manyTabsArePagedWithTheLastSlotAsThePageButton() {
        assertEquals(1, TabLayout.pages(7, 7));
        assertEquals(7, TabLayout.perPage(7, 7));
        assertEquals(6, TabLayout.perPage(20, 7));
        assertEquals(4, TabLayout.pages(20, 7), "6 + 6 + 6 + 2");
        assertEquals(1, TabLayout.perPage(5, 2), "one tab and the page button");
        assertEquals(5, TabLayout.pages(5, 2));
    }

    // ---- Order ----

    @Test
    void aRefreshKeepsTabsWhereTheyAreAndAppendsNewOnes() {
        assertEquals(List.of("a", "c", "d"), TabOrder.merge(List.of("a", "b", "c"), List.of("d", "c", "a")),
                "b is gone, a and c keep their places, d is new");
        assertEquals(List.of("x", "y"), TabOrder.merge(List.of(), List.of("x", "y")), "first scan: by distance");
        assertEquals(List.of(), TabOrder.merge(List.of("a"), List.of()));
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
