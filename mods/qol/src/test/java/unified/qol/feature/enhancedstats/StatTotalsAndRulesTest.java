package unified.qol.feature.enhancedstats;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Exact totals (§4.1) and which Items rows exist, including blocks vanilla cannot show (Q-ES3). */
class StatTotalsAndRulesTest {
    @Test
    void totalsAreExactLongSumsAndFlagSaturation() {
        StatTotal t = StatTotal.of(List.of(1, 2, 3));
        assertEquals(6, t.sum());
        assertEquals(3, t.sources());
        assertFalse(t.saturated());
        StatTotal big = StatTotal.of(List.of(Integer.MAX_VALUE, Integer.MAX_VALUE, 2));
        assertEquals(2L * Integer.MAX_VALUE + 2, big.sum(), "no int overflow");
        assertTrue(big.saturated(), "a capped counter makes the total a lower bound");
        StatTotal partial = StatTotal.of(List.of(-1, 5, -1));
        assertEquals(5, partial.sum(), "not applicable is skipped, never counted as 0");
        assertEquals(1, partial.sources());
        assertEquals(0, StatTotal.of(List.of()).sum());
    }

    @Test
    void movementTotalHasSixteenDistancesAndNoFalling() {
        assertEquals(16, StatsData.MOVEMENT_IDS.size());
        assertFalse(StatsData.MOVEMENT_IDS.contains("minecraft:fall_one_cm"), "Q-ES4");
        assertEquals(16, StatsData.MOVEMENT_IDS.stream().distinct().count(), "no double counting");
    }

    // Blocks and items as plain strings: "torch" places "torch_block"; "wall_torch_block" has the torch as its item
    // but the torch does not place it; "cave_vines_plant" has no item; "dirt" places "dirt_block".
    private static final Map<String, String> ITEM_OF = Map.of("torch_block", "torch", "wall_torch_block", "torch",
            "dirt_block", "dirt");
    private static final Map<String, String> BLOCK_OF = Map.of("torch", "torch_block", "dirt", "dirt_block");

    private static ItemRowRules.Plan<String, String> plan(List<String> itemsWithCounters, Map<String, Integer> mined) {
        return ItemRowRules.plan(itemsWithCounters, mined, ITEM_OF::get, BLOCK_OF::get);
    }

    @Test
    void minedBlocksAppearOnceEvenWhenVanillaHidesThem() {
        var mined = new LinkedHashMap<String, Integer>();
        mined.put("wall_torch_block", 12); // vanilla: torch row reading the standing torch's 0
        mined.put("cave_vines_plant", 3); // vanilla: dropped (no item)
        mined.put("dirt_block", 40);
        mined.put("stone_block", 0); // recorded zero: no row, as vanilla
        var plan = plan(List.of("apple"), mined);
        assertEquals(List.of("apple", "dirt"), plan.items(), "items with counters, then items of mined blocks");
        assertEquals(List.of("wall_torch_block", "cave_vines_plant"), plan.blocksOnly());
    }

    @Test
    void aMinedBlockWithItsOwnItemIsNotRepeated() {
        var plan = plan(List.of("torch"), Map.of("torch_block", 5, "wall_torch_block", 2));
        assertEquals(List.of("torch"), plan.items());
        assertEquals(List.of("wall_torch_block"), plan.blocksOnly(), "only the hidden one gets its own row");
    }
}
