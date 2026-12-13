package unified.qol.feature.targetinfo;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import unified.protocol.capability.BlockProgress;

class BlockProgressLinesTest {
    @Test
    void furnaceShowsPercentOnlyWithTotalsAndOmitsElapsedCountdowns() {
        BlockProgress.Furnace f = BlockProgress.furnace(1000, false, 1500, 1600, 50, 200);
        assertEquals(List.of(DetailLine.of(BlockProgressLines.COOKING, 25, "0:08"),
                DetailLine.of(BlockProgressLines.FUEL_PERCENT, 94, "1:15")), BlockProgressLines.of(f, 1000, 20));
        // 100 ticks later: 75 % cooked, client-side countdown.
        assertEquals(DetailLine.of(BlockProgressLines.COOKING, 75, "0:03"), BlockProgressLines.of(f, 1100, 20).get(0));
        // Cooking ran out by the client's clock: no cooking row until the next answer; fuel still counts.
        assertEquals(List.of(DetailLine.of(BlockProgressLines.FUEL_PERCENT, 82, "1:05")),
                BlockProgressLines.of(f, 1200, 20));
        // Paper: total burn time unknown, so no fuel percentage.
        BlockProgress.Furnace paper = BlockProgress.furnace(1000, false, 1500, 0, 50, 200);
        assertEquals(DetailLine.of(BlockProgressLines.FUEL, "1:15"), BlockProgressLines.of(paper, 1000, 20).get(1));
        // Frozen server: paused, not counting.
        BlockProgress.Furnace frozen = BlockProgress.furnace(1000, true, 1500, 1600, 50, 200);
        assertEquals(DetailLine.of(BlockProgressLines.COOKING, 25, DetailLine.of(BlockProgressLines.PAUSED, "0:08")),
                BlockProgressLines.of(frozen, 1400, 20).get(0));
        assertEquals(List.of(), BlockProgressLines.of(BlockProgress.furnace(1000, false, 0, 0, 0, 0), 1000, 20));
    }

    @Test
    void brewingHiveComparatorLectern() {
        assertEquals(List.of(DetailLine.of(BlockProgressLines.BREWING_PERCENT, 50, "0:10"),
                DetailLine.of(BlockProgressLines.BREWING_FUEL, 19)),
                BlockProgressLines.of(BlockProgress.brewing(0, false, 19, 200, 400), 0, 20));
        assertEquals(List.of(DetailLine.of(BlockProgressLines.BREWING, "0:10"),
                DetailLine.of(BlockProgressLines.BREWING_FUEL, 3)),
                BlockProgressLines.of(BlockProgress.brewing(0, false, 3, 200, 0), 0, 20));
        assertEquals(List.of(DetailLine.of(BlockProgressLines.BREWING_FUEL, 0)),
                BlockProgressLines.of(BlockProgress.brewing(0, false, 0, 0, 0), 0, 20));
        assertEquals(List.of(DetailLine.of(BlockProgressLines.BEES, 2, 3)),
                BlockProgressLines.of(new BlockProgress.Hive(2, 3), 0, 20));
        assertEquals(List.of(DetailLine.of(BlockProgressLines.OUTPUT, 7)),
                BlockProgressLines.of(new BlockProgress.Comparator(7), 0, 20));
        assertEquals(List.of(DetailLine.of(BlockProgressLines.PAGE, 3, 5)),
                BlockProgressLines.of(new BlockProgress.Lectern(2, 5), 0, 20));
        assertEquals(List.of(), BlockProgressLines.of(new BlockProgress.Lectern(0, 0), 0, 20));
    }
}
