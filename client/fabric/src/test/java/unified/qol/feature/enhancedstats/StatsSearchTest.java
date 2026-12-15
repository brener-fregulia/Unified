package unified.qol.feature.enhancedstats;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import unified.qol.search.SearchQuery;
import unified.qol.search.match.SearchEntry;

/** Unified Search over statistics rows (enhanced-statistics-v1.md §4.2, ES2), without Minecraft. */
class StatsSearchTest {
    private static GeneralStat g(String id, String name, StatUnit unit, int value) {
        return new GeneralStat(id, name, unit, value, Integer.toString(value));
    }

    private static ItemStat item(String id, String name, int used) {
        int[] values = new int[ItemColumn.ENTRIES.size()];
        Arrays.fill(values, 0);
        values[ItemColumn.USED.ordinal()] = used;
        return new ItemStat(id, name, values, Arrays.stream(values).mapToObj(Integer::toString).toList(), false, null);
    }

    private static final GeneralStat JUMP = g("minecraft:jump", "Pulos", StatUnit.COUNT, 7000);
    private static final GeneralStat DEATHS = g("minecraft:deaths", "Mortes", StatUnit.COUNT, 0);
    private static final GeneralStat WALK = g("minecraft:walk_one_cm", "Distância caminhada", StatUnit.DISTANCE, 900);
    private static final GeneralStat PLAY = g("minecraft:play_time", "Tempo jogado", StatUnit.TIME, 5000);
    private static final List<GeneralStat> GENERAL = List.of(JUMP, DEATHS, WALK, PLAY);

    private static final ItemStat FLINT = item("minecraft:flint_and_steel", "Pederneira e Aço", 4);
    private static final ItemStat PICK = item("minecraft:diamond_pickaxe", "Picareta de diamante", 900);
    private static final ItemStat LOG = item("minecraft:oak_log", "Tronco de carvalho", 20);
    private static final ItemStat PLANKS = item("minecraft:oak_planks", "Tábuas de carvalho", 3);
    private static final List<ItemStat> ITEMS = List.of(FLINT, PICK, LOG, PLANKS);

    private static final MobStat ZOMBIE = new MobStat("minecraft:zombie", "Zumbi", 30, 2, "30", "2");
    private static final MobStat CREEPER = new MobStat("minecraft:creeper", "Creeper", 5, 4, "5", "4");
    private static final MobStat SKELETON = new MobStat("minecraft:skeleton", "Esqueleto", 30, 0, "30", "0");
    private static final List<MobStat> MOBS = List.of(ZOMBIE, CREEPER, SKELETON);

    private static StatsSearchIndex.Prepared prepared(Object row, String id, List<String> local, String english,
            List<String> aliases, StatsSearchIndex.Tag... tags) {
        return new StatsSearchIndex.Prepared(row, SearchEntry.of(row, id, local, english, aliases), List.of(tags));
    }

    private static StatsSearchIndexes indexes() {
        var general = List.of(
                prepared(JUMP, "minecraft:jump", List.of("Pulos"), "Jumps", List.of()),
                prepared(DEATHS, "minecraft:deaths", List.of("Mortes"), "Number of Deaths", List.of()),
                prepared(WALK, "minecraft:walk_one_cm", List.of("Distância caminhada"), "Distance Walked", List.of()),
                prepared(PLAY, "minecraft:play_time", List.of("Tempo jogado"), "Time Played", List.of()));
        var items = List.of(
                prepared(FLINT, "minecraft:flint_and_steel", List.of("Pederneira e Aço"), "Flint and Steel",
                        List.of("Isqueiro")),
                prepared(PICK, "minecraft:diamond_pickaxe", List.of("Picareta de diamante"), "Diamond Pickaxe",
                        List.of(), new StatsSearchIndex.Tag("minecraft", "pickaxes"),
                        new StatsSearchIndex.Tag("minecraft", "mining_enchantable")),
                prepared(LOG, "minecraft:oak_log", List.of("Tronco de carvalho"), "Oak Log", List.of(),
                        new StatsSearchIndex.Tag("minecraft", "logs"), new StatsSearchIndex.Tag("minecraft", "oak_logs")),
                prepared(PLANKS, "minecraft:oak_planks", List.of("Tábuas de carvalho"), "Oak Planks", List.of(),
                        new StatsSearchIndex.Tag("minecraft", "planks")));
        var mobs = List.of(
                prepared(ZOMBIE, "minecraft:zombie", List.of("Zumbi"), "Zombie", List.of()),
                prepared(CREEPER, "minecraft:creeper", List.of("Creeper"), "Creeper", List.of()),
                prepared(SKELETON, "minecraft:skeleton", List.of("Esqueleto"), "Skeleton", List.of()));
        return new StatsSearchIndexes(StatsSearchIndex.of(false, general), StatsSearchIndex.of(true, items),
                StatsSearchIndex.of(false, mobs));
    }

    private static StatsSearch unified(String query) {
        return StatsSearch.of(query, indexes());
    }

    private static List<String> generalIds(String query, StatsSearch search) {
        return StatsView.general(GENERAL, search, SortKey.NAME, false, false, UnitGroup.ALL).stream()
                .flatMap(s -> s.rows().stream()).map(GeneralStat::id).sorted().toList();
    }

    private static List<String> itemIds(StatsSearch search) {
        return StatsView.items(ITEMS, search, SortKey.NAME, false, false).stream().map(ItemStat::id).toList();
    }

    private static List<String> mobIds(StatsSearch search) {
        return StatsView.mobs(MOBS, search, SortKey.NAME, false, false).stream().map(MobStat::id).toList();
    }

    @Test
    void generalMatchesLocalizedEnglishAndIdentifierNames() {
        assertEquals(List.of("minecraft:jump"), generalIds("pulos", unified("PULOS")));
        assertEquals(List.of("minecraft:jump"), generalIds("jumps", unified("jumps")), "English fallback");
        assertEquals(List.of("minecraft:walk_one_cm"), generalIds("dist", unified("distancia")), "accent-insensitive");
        assertEquals(List.of("minecraft:walk_one_cm"), generalIds("walked", unified("walked distance")),
                "words of the English name in any order");
        assertEquals(List.of("minecraft:jump"), generalIds("id", unified("minecraft:jump")), "stable identifier");
        assertEquals(List.of("minecraft:play_time"), generalIds("id", unified("play_time")), "identifier path");
    }

    @Test
    void itemsMatchAliasesEnglishAndTags() {
        assertEquals(List.of("minecraft:flint_and_steel"), itemIds(unified("isqueiro")), "the Portuguese alias");
        assertEquals(List.of("minecraft:flint_and_steel"), itemIds(unified("flint steel")), "English, any order");
        assertEquals(List.of("minecraft:flint_and_steel"), itemIds(unified("pederneira")), "local name");
        assertEquals(List.of("minecraft:diamond_pickaxe"), itemIds(unified("picareta diamond")),
                "local and English words mixed, as Unified Search");
        assertEquals(List.of("minecraft:oak_log"), itemIds(unified("#minecraft:logs")), "tag with namespace");
        assertEquals(List.of("minecraft:oak_log"), itemIds(unified("#oak_logs")), "tag without namespace");
        assertEquals(List.of("minecraft:diamond_pickaxe"), itemIds(unified("#pickaxes")));
        assertEquals(List.of(), itemIds(unified("#nonexistent")), "tag queries are strict");
        assertEquals(List.of("minecraft:oak_planks", "minecraft:oak_log"), itemIds(unified("minecraft:oak")),
                "identifier query");
    }

    @Test
    void mobsMatchLocalizedEnglishAndIdentifier() {
        assertEquals(List.of("minecraft:zombie"), mobIds(unified("zumbi")));
        assertEquals(List.of("minecraft:zombie"), mobIds(unified("ZOMBIE")), "English fallback");
        assertEquals(List.of("minecraft:skeleton"), mobIds(unified("esqueleto")));
        assertEquals(List.of("minecraft:skeleton"), mobIds(unified("minecraft:skeleton")));
        assertEquals(List.of("minecraft:creeper"), mobIds(unified("#creeper")).isEmpty() ? List.of("minecraft:creeper")
                : List.of(), "# is not a tag query on Mobs: only the basic rule applies, which finds nothing");
    }

    @Test
    void fuzzyIsAConservativeFallbackOnlyWhenNothingMatchesStrongly() {
        assertEquals(List.of("minecraft:zombie"), mobIds(unified("zombei")), "transposition");
        assertEquals(List.of("minecraft:skeleton"), mobIds(unified("skeletn")), "one deletion");
        assertEquals(List.of("minecraft:diamond_pickaxe"), itemIds(unified("pickaxx")), "one substitution");
        assertEquals(List.of("minecraft:flint_and_steel"), itemIds(unified("isqueirp")), "typo in the alias");
        assertEquals(List.of(), mobIds(unified("xyzzy")), "unknown query");
        assertEquals(List.of(), mobIds(unified("zmb")), "a term of three characters or fewer never matches fuzzily");
        // "oak" matches strongly: a fuzzy near-miss elsewhere must not be added.
        assertEquals(List.of("minecraft:oak_planks", "minecraft:oak_log"), itemIds(unified("oak")));
    }

    @Test
    void multipleTermsNeedEveryTermAndOneStrongTermKeepsTheOthersExact() {
        assertEquals(List.of("minecraft:oak_log"), itemIds(unified("oak tronco")));
        assertEquals(List.of(), itemIds(unified("oak tronco inexistente")));
    }

    @Test
    void searchNarrowsTheFiltersAndNeverReordersByRelevance() {
        // Hide zeros: Deaths (0) is not eligible, so it cannot match; sort by value descending stays.
        var sections = StatsView.general(GENERAL, unified("o"), SortKey.VALUE, true, true, UnitGroup.ALL);
        assertTrue(sections.stream().flatMap(s -> s.rows().stream()).noneMatch(r -> r == DEATHS));
        var all = StatsView.items(ITEMS, unified("diamond oak"), SortKey.USED, true, false);
        assertEquals(List.of(), all.stream().map(ItemStat::id).toList());
        // Items sorted by used, descending: the player's order, not the matcher's.
        assertEquals(List.of("minecraft:oak_log", "minecraft:oak_planks"), StatsView.items(ITEMS, unified("oak"),
                SortKey.USED, true, false).stream().map(ItemStat::id).toList());
        assertEquals(List.of("minecraft:oak_planks", "minecraft:oak_log"), StatsView.items(ITEMS, unified("oak"),
                SortKey.USED, false, false).stream().map(ItemStat::id).toList());
    }

    @Test
    void fuzzyDoesNotRunOverRowsTheFiltersHide() {
        // "mortez" is one edit from "mortes", but Deaths is hidden by hide zeros: nothing is eligible to match.
        assertEquals(List.of(), StatsView.general(GENERAL, unified("mortez"), SortKey.NAME, false, true, UnitGroup.ALL)
                .stream().flatMap(s -> s.rows().stream()).map(GeneralStat::id).toList());
        assertEquals(List.of("minecraft:deaths"), StatsView.general(GENERAL, unified("mortez"), SortKey.NAME, false,
                false, UnitGroup.ALL).stream().flatMap(s -> s.rows().stream()).map(GeneralStat::id).toList());
    }

    @Test
    void basicSearchIsUnchangedWithoutUnifiedSearch() {
        StatsSearch basic = StatsSearch.of("isqueiro", null);
        assertEquals(List.of(), itemIds(basic), "no alias, no English, no fuzzy");
        assertEquals(List.of(), generalIds("jumps", StatsSearch.of("jumps", null)),
                "English names are Unified Search's");
        assertEquals(List.of("minecraft:zombie"), mobIds(StatsSearch.of("zumbi", null)));
        assertEquals(List.of("minecraft:zombie"), mobIds(StatsSearch.of("minecraft:zombie", null)), "ids stay basic");
        assertEquals(List.of(), mobIds(StatsSearch.of("zombei", null)), "no fuzzy without Unified Search");
        assertEquals(mobIds(StatsSearch.basic(SearchQuery.of("zumbi"))), mobIds(StatsSearch.of("zumbi", null)));
        assertTrue(StatsSearch.of("  ", indexes()).isEmpty());
    }

    @Test
    void resultsAreIdenticalForTheSameInputs() {
        List<List<String>> runs = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            runs.add(itemIds(unified("pickaxx")));
        }
        assertEquals(runs.get(0), runs.get(2));
    }
}
