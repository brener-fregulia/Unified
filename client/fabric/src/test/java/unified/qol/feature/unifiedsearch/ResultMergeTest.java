package unified.qol.feature.unifiedsearch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import unified.qol.search.match.ItemMatcher;
import unified.qol.search.match.ItemQuery;
import unified.qol.search.match.SearchEntry;
import unified.qol.search.match.SearchGeneration;
import unified.qol.search.match.SearchResult;
import unified.qol.search.match.SearchSnapshot;

/** §4.1 merge: host results first and unchanged, Unified-only entries appended, compared by host identity. */
class ResultMergeTest {
    /** A host entry with value equality but distinct identity, like two enchanted books of one item. */
    record Stack(String id, String name) {
    }

    private static SearchSnapshot<Stack> snapshot(List<Stack> host) {
        List<SearchEntry<Stack>> entries = new ArrayList<>();
        for (Stack s : host) {
            entries.add(SearchEntry.of(s, s.id(), List.of(s.name()), null, List.of()));
        }
        return SearchSnapshot.of(entries, SearchGeneration.INITIAL);
    }

    @Test
    void vanillaFirstInItsOrderThenUnifiedOnlyEntries() {
        Stack elytra = new Stack("minecraft:elytra", "Élitros");
        Stack book1 = new Stack("minecraft:enchanted_book", "Livro Encantado");
        Stack book2 = new Stack("minecraft:enchanted_book", "Livro Encantado");
        Stack torch = new Stack("minecraft:torch", "Tocha");
        SearchSnapshot<Stack> snapshot = snapshot(List.of(elytra, book1, book2, torch));
        // The host found book2 then torch (its order, whatever Unified's ranking would be).
        List<Stack> vanilla = List.of(book2, torch);
        SearchResult<Stack> unified = ItemMatcher.search(snapshot, ItemQuery.of("livro"), true);
        List<Stack> merged = ResultMerge.append(vanilla, unified);
        assertEquals(List.of(book2, torch, book1), merged, "book1 is equal to book2 but a separate entry");
        assertSame(book1, merged.get(2));
    }

    @Test
    void nothingNewReturnsTheHostListItself() {
        Stack elytra = new Stack("minecraft:elytra", "Élitros");
        SearchSnapshot<Stack> snapshot = snapshot(List.of(elytra));
        List<Stack> vanilla = List.of(elytra);
        assertSame(vanilla, ResultMerge.append(vanilla, ItemMatcher.search(snapshot, ItemQuery.of("elitros"), true)));
        assertSame(vanilla, ResultMerge.append(vanilla, SearchResult.empty()));
    }

    @Test
    void severalEntriesOfOneHostEntryAppearOnce() {
        // A recipe collection with two result items: two snapshot entries, one host entry.
        Object collection = new Object();
        SearchSnapshot<Object> snapshot = SearchSnapshot.of(List.of(
                SearchEntry.of(collection, "minecraft:oak_planks", List.of("Tábuas de Carvalho"), "Oak Planks",
                        List.of()),
                SearchEntry.of(collection, "minecraft:birch_planks", List.of("Tábuas de Bétula"), "Birch Planks",
                        List.of())), SearchGeneration.INITIAL);
        List<Object> merged = ResultMerge.append(List.of(), ItemMatcher.search(snapshot, ItemQuery.of("planks"),
                false));
        assertEquals(1, merged.size());
        assertSame(collection, merged.get(0));
    }

    @Test
    void nativeResultsSuppressTheFuzzyFallback() {
        Stack elytra = new Stack("minecraft:elytra", "Élitros");
        Stack other = new Stack("minecraft:stone", "Pedra");
        SearchSnapshot<Stack> snapshot = snapshot(List.of(elytra, other));
        SearchResult<Stack> withHost = ItemMatcher.search(snapshot, ItemQuery.of("elitrso"), true);
        assertEquals(List.of(other), ResultMerge.append(List.of(other), withHost), "host found something: no fuzzy");
        SearchResult<Stack> alone = ItemMatcher.search(snapshot, ItemQuery.of("elitrso"), false);
        assertEquals(List.of(elytra), ResultMerge.append(List.of(), alone), "host and strong empty: fuzzy");
    }
}
