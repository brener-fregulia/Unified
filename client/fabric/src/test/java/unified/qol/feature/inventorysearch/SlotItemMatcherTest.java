package unified.qol.feature.inventorysearch;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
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
            (slot, item) -> SearchEntry.of(slot, item.id(), List.of(item.local()), item.english(), item.aliases()),
            () -> 1L);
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
        BitSet bits = matcher.match(slots, version, InventoryQuery.of(raw));
        List<Integer> out = new ArrayList<>();
        bits.stream().forEach(out::add);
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
}
