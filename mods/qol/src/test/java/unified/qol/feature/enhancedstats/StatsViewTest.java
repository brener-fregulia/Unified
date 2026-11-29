package unified.qol.feature.enhancedstats;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import unified.qol.search.SearchQuery;

/** Search, sorting, filters and grouping (enhanced-statistics-v1.md §4), per tab. */
class StatsViewTest {
    private static GeneralStat g(String id, String name, StatUnit unit, int value) {
        return new GeneralStat(id, name, unit, value, Integer.toString(value));
    }

    private static final List<GeneralStat> GENERAL = List.of(
            g("minecraft:play_time", "Tempo jogado", StatUnit.TIME, 5000),
            g("minecraft:time_since_death", "Tempo desde a última morte", StatUnit.TIME, 0),
            g("minecraft:walk_one_cm", "Distância caminhada", StatUnit.DISTANCE, 900),
            g("minecraft:sprint_one_cm", "Distância correndo", StatUnit.DISTANCE, 900),
            g("minecraft:damage_taken", "Dano recebido", StatUnit.DAMAGE, 35),
            g("minecraft:jump", "Pulos", StatUnit.COUNT, 7000),
            g("minecraft:deaths", "Mortes", StatUnit.COUNT, 0),
            g("examplemod:custom", "Pontos de mod", StatUnit.OTHER, 3));

    private static List<String> ids(List<GeneralSection> sections) {
        return sections.stream().flatMap(s -> s.rows().stream()).map(GeneralStat::id).toList();
    }

    @Test
    void generalGroupsByUnitInFixedOrderAndNeverMixesUnits() {
        var sections = StatsView.general(GENERAL, SearchQuery.EMPTY, SortKey.VALUE, true, false, UnitGroup.ALL);
        assertEquals(List.of(StatUnit.TIME, StatUnit.DISTANCE, StatUnit.DAMAGE, StatUnit.COUNT, StatUnit.OTHER),
                sections.stream().map(GeneralSection::unit).toList());
        // Value sort happens inside each unit: 7000 jumps never come before 5000 ticks of play time.
        assertEquals("minecraft:play_time", sections.getFirst().rows().getFirst().id());
        assertEquals(List.of("minecraft:jump", "minecraft:deaths"), sections.get(3).rows().stream()
                .map(GeneralStat::id).toList());
        var onlyDistance = StatsView.general(GENERAL, SearchQuery.EMPTY, SortKey.NAME, false, false,
                UnitGroup.DISTANCE);
        assertEquals(1, onlyDistance.size());
        assertEquals(StatUnit.DISTANCE, onlyDistance.getFirst().unit());
    }

    @Test
    void searchIgnoresCaseAndAccentsAndNeedsEveryWord() {
        assertEquals(List.of("minecraft:walk_one_cm", "minecraft:sprint_one_cm"),
                ids(StatsView.general(GENERAL, SearchQuery.of("distancia"), SortKey.NAME, false, false,
                        UnitGroup.ALL)));
        assertEquals(List.of("minecraft:time_since_death"), ids(StatsView.general(GENERAL,
                SearchQuery.of("TEMPO   morte"), SortKey.NAME, false, false, UnitGroup.ALL)));
        assertEquals(List.of("minecraft:jump"), ids(StatsView.general(GENERAL, SearchQuery.of("minecraft:jump"),
                SortKey.NAME, false, false, UnitGroup.ALL)), "ids are searchable");
        assertEquals(List.of("examplemod:custom"), ids(StatsView.general(GENERAL, SearchQuery.of("examplemod"),
                SortKey.NAME, false, false, UnitGroup.ALL)), "mod statistics are searchable");
    }

    @Test
    void hideZerosIsExplicit() {
        assertEquals(8, ids(StatsView.general(GENERAL, SearchQuery.EMPTY, SortKey.NAME, false, false,
                UnitGroup.ALL)).size(), "nothing hidden by default");
        List<String> shown = ids(StatsView.general(GENERAL, SearchQuery.EMPTY, SortKey.NAME, false, true,
                UnitGroup.ALL));
        assertEquals(6, shown.size());
        assertTrue(!shown.contains("minecraft:deaths") && !shown.contains("minecraft:time_since_death"));
    }

    @Test
    void tiesAreBrokenByNameThenIdWhateverTheDirection() {
        // Two distances with the same value: their order is the same ascending and descending.
        var asc = StatsView.general(GENERAL, SearchQuery.EMPTY, SortKey.VALUE, false, false, UnitGroup.DISTANCE);
        var desc = StatsView.general(GENERAL, SearchQuery.EMPTY, SortKey.VALUE, true, false, UnitGroup.DISTANCE);
        assertEquals(List.of("minecraft:walk_one_cm", "minecraft:sprint_one_cm"), ids(asc), "caminhada < correndo");
        assertEquals(ids(asc), ids(desc));
        var names = StatsView.general(GENERAL, SearchQuery.EMPTY, SortKey.NAME, true, false, UnitGroup.TIME);
        assertEquals(List.of("minecraft:play_time", "minecraft:time_since_death"), ids(names), "Z→A: jogado > desde");
    }

    private static ItemStat item(String id, String name, int... values) {
        return new ItemStat(id, name, values, java.util.Arrays.stream(values)
                .mapToObj(v -> v < 0 ? "-" : Integer.toString(v)).toList(), false, null);
    }

    private static final List<ItemStat> ITEMS = List.of(
            item("minecraft:stone", "Stone", 50, 0, 0, 10, 40, 1),
            item("minecraft:diamond_pickaxe", "Diamond Pickaxe", -1, 2, 3, 900, 0, 0),
            item("minecraft:torch", "Torch", 0, 0, 64, 60, 0, 0),
            item("minecraft:apple", "Apple", -1, 0, 0, 5, 5, 0));

    private static List<String> itemIds(SortKey key, boolean descending, boolean hideZeros, String query) {
        return StatsView.items(ITEMS, SearchQuery.of(query), key, descending, hideZeros).stream().map(ItemStat::id)
                .toList();
    }

    @Test
    void itemsSortAlphabeticallyByDefaultAndByEveryColumn() {
        assertEquals(List.of("minecraft:apple", "minecraft:diamond_pickaxe", "minecraft:stone", "minecraft:torch"),
                itemIds(SortKey.NAME, false, false, ""));
        assertEquals(List.of("minecraft:stone", "minecraft:torch", "minecraft:apple", "minecraft:diamond_pickaxe"),
                itemIds(SortKey.MINED, true, false, ""), "not applicable (non-blocks) last, by name");
        assertEquals(List.of("minecraft:torch", "minecraft:stone", "minecraft:apple", "minecraft:diamond_pickaxe"),
                itemIds(SortKey.MINED, false, false, ""), "ascending: still last");
        assertEquals(List.of("minecraft:diamond_pickaxe", "minecraft:torch", "minecraft:stone", "minecraft:apple"),
                itemIds(SortKey.USED, true, false, ""));
        assertEquals(List.of("minecraft:torch", "minecraft:diamond_pickaxe", "minecraft:apple", "minecraft:stone"),
                itemIds(SortKey.CRAFTED, true, false, ""), "zeros tie: by name");
        assertEquals(List.of("minecraft:stone", "minecraft:apple"), itemIds(SortKey.PICKED_UP, true, true, ""),
                "hide zeros drops rows whose sorted column is 0");
        assertEquals(List.of("minecraft:diamond_pickaxe"), itemIds(SortKey.NAME, false, false, "pickaxe diamond"));
    }

    @Test
    void mobsSortByNameKilledAndKilledBy() {
        var mobs = List.of(new MobStat("minecraft:zombie", "Zombie", 30, 2, "30", "2"),
                new MobStat("minecraft:creeper", "Creeper", 5, 4, "5", "4"),
                new MobStat("minecraft:skeleton", "Skeleton", 30, 0, "30", "0"));
        assertEquals(List.of("minecraft:creeper", "minecraft:skeleton", "minecraft:zombie"),
                StatsView.mobs(mobs, SearchQuery.EMPTY, SortKey.NAME, false, false).stream().map(MobStat::id).toList());
        assertEquals(List.of("minecraft:skeleton", "minecraft:zombie", "minecraft:creeper"),
                StatsView.mobs(mobs, SearchQuery.EMPTY, SortKey.KILLED, true, false).stream().map(MobStat::id)
                        .toList(), "30/30 tie by name");
        assertEquals(List.of("minecraft:creeper", "minecraft:zombie"),
                StatsView.mobs(mobs, SearchQuery.EMPTY, SortKey.KILLED_BY, true, true).stream().map(MobStat::id)
                        .toList());
    }
}
