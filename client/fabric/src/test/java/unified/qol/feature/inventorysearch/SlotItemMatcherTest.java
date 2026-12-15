package unified.qol.feature.inventorysearch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import unified.qol.search.SearchableText;
import unified.qol.search.match.SearchEntry;

/**
 * Inventory Search's matching since US2.1 (inventory-search-v1.md §4, Q-USR7 revised): V1's substring rule plus
 * Unified Search's names, English, aliases and fuzzy fallback for plain text; strict registry identifiers and tags.
 * Plain values stand in for item stacks; pt_br is the active language.
 */
class SlotItemMatcherTest {
    /** A stand-in stack: registry id, pt_br name, English name, aliases, tags ("ns:path"), enchantment text. */
    record Item(String id, String local, @Nullable String english, List<String> aliases, List<String> tags,
            String enchantments) {
    }

    private static final Item OAK_LOG = new Item("minecraft:oak_log", "Tronco de Carvalho", "Oak Log", List.of(),
            List.of("minecraft:logs", "minecraft:oak_logs", "minecraft:logs_that_burn"), "");
    private static final Item STRIPPED = new Item("minecraft:stripped_oak_log", "Tronco de Carvalho Descascado",
            "Stripped Oak Log", List.of(), List.of("minecraft:logs", "minecraft:oak_logs"), "");
    private static final Item PLANKS = new Item("minecraft:oak_planks", "Tábuas de Carvalho", "Oak Planks", List.of(),
            List.of("minecraft:planks"), "");
    private static final Item FLINT_AND_STEEL = new Item("minecraft:flint_and_steel", "Pederneira", "Flint and Steel",
            List.of("isqueiro"), List.of(), "");
    private static final Item ELYTRA = new Item("minecraft:elytra", "Élitros", "Elytra", List.of(), List.of(), "");
    private static final Item SWORD = new Item("minecraft:diamond_sword", "Espada de Diamante", "Diamond Sword",
            List.of(), List.of("minecraft:swords"), "Afiação");
    private static final Item MODDED_LOG = new Item("othermod:maple_log", "Tronco de Bordo", "Maple Log", List.of(),
            List.of("c:logs"), "");

    private final List<@Nullable SlotItem<Item>> slots = new ArrayList<>();
    private final SlotItemMatcher<Item> matcher = new SlotItemMatcher<>(
            (host, item) -> SearchEntry.of(host, item.id(), List.of(item.local()), item.english(), item.aliases()),
            item -> item, () -> 1L);
    private int version;

    private void fill(@Nullable Item... items) {
        slots.clear();
        for (Item item : items) {
            slots.add(item == null ? null : prepare(item));
        }
        version++;
    }

    private static SlotItem<Item> prepare(Item item) {
        String[] id = item.id().split(":");
        List<SlotItem.TagId> tags = item.tags().stream()
                .map(t -> new SlotItem.TagId(t.split(":")[0], t.split(":")[1])).toList();
        return new SlotItem<>(item, SearchableText.of(item.local(), item.id(), item.enchantments()), id[0], id[1],
                tags);
    }

    private List<Integer> search(String raw) {
        SlotMarks marks = matcher.match(slots, version, InventoryQuery.of(raw));
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < marks.size(); i++) {
            if (marks.depth(i) != SlotMarks.NONE) {
                out.add(i);
            }
        }
        return out;
    }

    @Test
    void plainTextFindsLocalEnglishAliasesAndMixedLanguages() {
        fill(OAK_LOG, PLANKS, FLINT_AND_STEEL, null, ELYTRA, SWORD);
        assertEquals(List.of(0), search("tronco"), "local name");
        assertEquals(List.of(0), search("oak log"), "English name under pt_br");
        assertEquals(List.of(2), search("isqueiro"), "curated historical alias");
        assertEquals(List.of(4), search("elitros"), "accent-insensitive");
        assertEquals(List.of(5), search("espada diamond"), "mixed languages");
        assertEquals(List.of(5), search("afiacao"), "V1: enchantment names still found");
        assertEquals(List.of(5), search("diamond_sword"), "V1: id text in plain queries still found");
    }

    @Test
    void fuzzyOnlyWhenNothingMatchesStrongly() {
        fill(OAK_LOG, ELYTRA, FLINT_AND_STEEL);
        assertEquals(List.of(1), search("elyrta"), "transposition, nothing else matches");
        assertEquals(List.of(2), search("pedrneira"), "deletion");
        fill(OAK_LOG, ELYTRA, new Item("minecraft:paper", "Papel", "Paper", List.of(), List.of(), "elitrso"));
        assertEquals(List.of(2), search("elitrso"), "a V1 match (here: lore-like text) suppresses the fuzzy fallback");
        assertEquals(List.of(), search("xyzzy"));
        assertEquals(List.of(), search("bwo"), "three letters: no fuzzy");
    }

    @Test
    void identifiersAreStrictAndNeverTags() {
        fill(OAK_LOG, STRIPPED, PLANKS, MODDED_LOG);
        assertEquals(List.of(0, 1), search("minecraft:oak_log"), "contains, as vanilla's identifier search");
        assertEquals(List.of(), search("minecraft:logs"), "an identifier query, not #minecraft:logs");
        assertEquals(List.of(3), search("othermod:"), "every item of a namespace");
        assertEquals(List.of(), search("minecraft:oak_lgo"), "no fuzzy for identifiers");
        assertEquals(List.of(0, 1, 2), search(":oak"), "empty namespace: any");
    }

    @Test
    void tagsUseTheItemsRealTags() {
        fill(OAK_LOG, STRIPPED, PLANKS, MODDED_LOG, FLINT_AND_STEEL, null);
        assertEquals(List.of(0, 1), search("#minecraft:logs"), "members only; planks and flint and steel are not");
        assertEquals(List.of(0, 1, 3), search("#logs"), "no namespace: any namespace (c:logs too)");
        assertEquals(List.of(0, 1, 3), search("#c:logs"),
                "vanilla's convention: the namespace part is contained, and \"minecraft\" contains \"c\"");
        assertEquals(List.of(2), search("#Minecraft:Planks"), "case-insensitive like vanilla");
        assertEquals(List.of(), search("#minecraft:lgos"), "no fuzzy for tags");
        assertEquals(List.of(), search("#tronco"), "tag queries never match names");
    }

    @Test
    void typingReusesOneSnapshotUntilTheSlotsChange() {
        fill(OAK_LOG, ELYTRA);
        search("e");
        search("el");
        search("ely");
        assertEquals(1, matcher.snapshotsBuilt());
        fill(Arrays.asList(ELYTRA, OAK_LOG).toArray(new Item[0]));
        assertEquals(List.of(0), search("ely"), "follows the moved item");
        assertEquals(2, matcher.snapshotsBuilt());
        search("#logs");
        assertEquals(2, matcher.snapshotsBuilt(), "structured queries need no snapshot");
    }

    @Test
    void emptySlotsAreNeverMatched() {
        fill(null, ELYTRA, null);
        assertEquals(List.of(1), search("elytra"));
        assertEquals(List.of(), search("   "));
    }

    // ---- US2.2: container contents ----

    private static final Item SHULKER = new Item("minecraft:shulker_box", "Caixa de Shulker", "Shulker Box", List.of(),
            List.of("minecraft:shulker_boxes"), "");
    private static final Item BUNDLE = new Item("minecraft:bundle", "Trouxa", "Bundle", List.of(),
            List.of("minecraft:bundles"), "");
    private static final Item PAPER = new Item("minecraft:paper", "Papel", "Paper", List.of(), List.of(), "");

    /** A container slot holding {@code contents} (depth, item) pairs. */
    private static SlotItem<Item> container(Item outer, Object... contents) {
        List<SlotItem.Nested<Item>> nested = new java.util.ArrayList<>();
        for (int i = 0; i < contents.length; i += 2) {
            nested.add(new SlotItem.Nested<>((Integer) contents[i], prepare((Item) contents[i + 1])));
        }
        return prepare(outer).withContents(nested);
    }

    private void fillSlots(SlotItem<Item>... items) {
        slots.clear();
        slots.addAll(Arrays.asList(items));
        version++;
    }

    private SlotMarks marks(String raw) {
        return matcher.match(slots, version, InventoryQuery.of(raw));
    }

    @Test
    void containerContentsMatchAtTheirDepth() {
        fillSlots(prepare(OAK_LOG), container(SHULKER, 1, PLANKS, 1, FLINT_AND_STEEL),
                container(BUNDLE, 1, BUNDLE, 2, ELYTRA), prepare(PAPER));
        SlotMarks m = marks("tronco");
        assertEquals(0, m.depth(0), "direct");
        assertEquals(SlotMarks.NONE, m.depth(1));
        assertEquals(1, marks("isqueiro").depth(1), "alias inside a shulker box");
        assertEquals(1, marks("oak planks").depth(1), "English name inside a shulker box");
        assertEquals(2, marks("elitros").depth(2), "inside a bundle inside a bundle");
        assertEquals(List.of(2), search("elytra"));
        assertEquals(List.of(1), search("#minecraft:planks"), "tags of nested items");
        assertEquals(List.of(1), search("minecraft:flint_and_steel"), "identifiers of nested items");
        assertEquals(List.of(), search("#minecraft:plnaks"), "structured queries stay strict inside containers");
    }

    @Test
    void theSmallestDepthWinsAndDirectMatchesComeFirst() {
        fillSlots(container(BUNDLE, 1, BUNDLE, 2, ELYTRA, 1, ELYTRA), container(BUNDLE, 1, PAPER));
        assertEquals(1, marks("elytra").depth(0), "found at depths 2 and 1: 1");
        SlotMarks bundles = marks("trouxa");
        assertEquals(0, bundles.depth(0), "the bundle itself matches: direct, though another bundle is inside");
        assertEquals(0, bundles.depth(1));
    }

    @Test
    void fuzzyFallbackIsGlobalAcrossDirectAndNestedItems() {
        // A strong match inside a container suppresses a fuzzy match elsewhere ...
        fillSlots(prepare(ELYTRA), container(SHULKER, 1, new Item("minecraft:name_tag", "Etiqueta", "Name Tag",
                List.of(), List.of(), "elitrso")));
        assertEquals(List.of(1), search("elitrso"), "V1 rule inside a container: no fuzzy elsewhere");
        // ... and a direct strong match suppresses fuzzy matches inside containers.
        fillSlots(container(SHULKER, 1, ELYTRA), prepare(new Item("minecraft:paper", "Papel", "Paper", List.of(),
                List.of(), "elyrta")));
        assertEquals(List.of(1), search("elyrta"));
        // With no strong match anywhere, the fuzzy fallback reaches nested items.
        fillSlots(prepare(OAK_LOG), container(SHULKER, 1, ELYTRA));
        SlotMarks fuzzy = marks("elyrta");
        assertEquals(1, fuzzy.depth(1));
        assertEquals(SlotMarks.NONE, fuzzy.depth(0));
    }

    @Test
    void oneEntryPerDistinctItemAndUnchangedItemsKeepTheirs() {
        fillSlots(container(SHULKER, 1, PAPER, 1, PAPER, 1, PAPER), prepare(PAPER), container(BUNDLE, 1, PAPER));
        assertEquals(List.of(0, 1, 2), search("papel"));
        long built = matcher.entriesBuilt();
        assertEquals(3, built, "shulker box, paper, bundle");
        fillSlots(container(SHULKER, 1, PAPER, 1, ELYTRA), prepare(PAPER), container(BUNDLE, 1, PAPER));
        assertEquals(List.of(0), search("elitros"), "changed contents are searched");
        assertEquals(built + 1, matcher.entriesBuilt(), "only the new item gets an entry");
    }

    @Test
    void countIsMatchingVisibleSlots() {
        var index = new SlotSearchIndex<SlotItem<Item>, SlotItem<Item>>((a, b) -> a == b, s -> s, s -> s);
        List<SlotItem<Item>> visible = List.of(container(SHULKER, 1, PAPER, 1, PAPER, 1, PAPER), prepare(OAK_LOG),
                container(BUNDLE, 1, OAK_LOG, 2, PAPER));
        index.refresh(visible.size(), "pt_br", visible::get);
        SlotMatches m = index.matches(InventoryQuery.of("papel"), false, matcher);
        assertEquals(2, m.count(), "three papers in one box count once");
        assertTrue(m.isMatch(0) && !m.isDirect(0) && m.nestedDepth(0) == 1);
        assertTrue(m.isDimmed(1));
        assertEquals(2, m.nestedDepth(2));
        SlotMatches logs = index.matches(InventoryQuery.of("#logs"), false, matcher);
        assertTrue(logs.isDirect(1) && logs.nestedDepth(2) == 1 && logs.count() == 2);
    }

    private record Stack(SlotItem<Item> item, int count) {}

    private final SlotSearchIndex<Stack, SlotItem<Item>> quantities = new SlotSearchIndex<>(
            (a, b) -> a.item().equals(b.item()), s -> s, Stack::item, Stack::count);

    private SlotMatches result(String query, Stack... items) {
        quantities.refresh(items.length, "pt_br", i -> items[i]);
        var q = InventoryQuery.of(query);
        return quantities.matches(q, q.isEmpty(), matcher);
    }

    @Test
    void repeatedMatchesCountUnitsAtEachLocationOnce() {
        var log = prepare(OAK_LOG);
        var first = new Stack(prepare(SHULKER).withContents(List.of(new SlotItem.Nested<>(1, log, 64, 0))), 1);
        var second = new Stack(prepare(SHULKER).withContents(List.of(
                new SlotItem.Nested<>(1, log, 64, 0), new SlotItem.Nested<>(1, log, 64, 1))), 1);
        for (String q : List.of("oak log", "tronco carvalho", "#logs", "minecraft:oak_log")) {
            var m = result(q, new Stack(log, 32), first, second);
            assertEquals(new SlotMatches.Totals(32, 192, 4, 2, false), m.totals());
            assertEquals(224, m.totals().units());
            assertEquals(64, m.inside(1));
            assertEquals(128, m.inside(2));
            assertEquals(3, m.count());
        }
        assertEquals(128, result("oak", first, first).totals().units(), "equal boxes in distinct slots");
    }

    @Test
    void countOnlyReusesMatchesAndPreparedDataAcrossSplitsMovesAndMerges() {
        var log = prepare(OAK_LOG);
        var a = new Stack(log, 32);
        var b = new Stack(log, 16);
        var before = result("carvalho", a, null);
        assertEquals(32, before.totals().units());
        assertEquals(16, result("carvalho", b, null).totals().units());
        assertEquals(1, quantities.getPreparedCount());
        assertEquals(1, matcher.snapshotsBuilt());
        assertEquals(32, before.totals().units());
        assertEquals(2, result("carvalho", b, b).totals().stacks());
        var merged = result("carvalho", null, a);
        assertEquals(32, merged.totals().units());
        assertEquals(1, merged.count());
        assertTrue(merged.isDirect(1));
        assertEquals(0, result("  ", null, a).totals().units());
        assertEquals(0, result("zzzzz", null, a).totals().units());
    }

    @Test
    void directWinsWithoutDiscardingBranchesOrApplyingLocalFuzzyFallback() {
        var root = new Stack(prepare(BUNDLE).withContents(List.of(
                new SlotItem.Nested<>(1, prepare(BUNDLE), 1, 0),
                new SlotItem.Nested<>(2, prepare(ELYTRA), 1, 0),
                new SlotItem.Nested<>(1, prepare(FLINT_AND_STEEL), 1, 1))), 1);
        var both = result("trouxa", root);
        assertTrue(both.isDirect(0));
        assertEquals(new SlotMatches.Totals(1, 1, 2, 1, false), both.totals());
        assertEquals(0, both.branchDepth(0, 0));
        assertEquals(1, result("isqueiro", root).totals().units());
        assertEquals(0, result("isqueiro", root).branchDepth(0, 1));
        assertEquals(1, result("elyrta", root).branchDepth(0, 0));
        var strong = new Stack(prepare(new Item("test:elyrta", "Elyrta", null, List.of(), List.of(), "")), 5);
        var suppressed = result("elyrta", root, strong);
        assertEquals(SlotMarks.NONE, suppressed.branchDepth(0, 0));
        assertEquals(5, suppressed.totals().units());
    }

    @Test
    void partialZeroAndWideTotals() {
        var broken = new Stack(prepare(SHULKER).withContents(List.of(), true), 1);
        var zero = result("paper", broken);
        assertEquals(0, zero.totals().units());
        assertTrue(zero.totals().partial() && zero.partial(0));
        var large = new Stack(prepare(PAPER), Integer.MAX_VALUE);
        assertEquals(4294967294L, result("paper", large, large, broken).totals().units());
        assertEquals(Long.MAX_VALUE, SlotMatches.Totals.add(Long.MAX_VALUE - 1, 10));
        assertEquals("1.234", new SearchQuantities("pt_br").format(1234, false));
        assertEquals("1,234", new SearchQuantities("en_us").format(1234, false));
    }
}
