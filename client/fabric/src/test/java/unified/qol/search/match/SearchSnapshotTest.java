package unified.qol.search.match;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import unified.qol.search.alias.AliasCatalog;

/** Prepared entries, snapshots and generations (unified-search-v1.md §9). */
class SearchSnapshotTest {
    @Test
    void callerCollectionsCannotChangeASnapshot() {
        List<String> names = new ArrayList<>(List.of("Élitros"));
        List<String> aliases = new ArrayList<>(List.of("asas"));
        SearchEntry<String> entry = SearchEntry.of("elytra", "minecraft:elytra", names, "Elytra", aliases);
        names.set(0, "Graveto");
        aliases.clear();
        assertEquals(List.of("elitros", "elytra", "asas"), entry.fields().stream().map(SearchField::folded).toList());

        List<SearchEntry<String>> entries = new ArrayList<>(List.of(entry));
        SearchSnapshot<String> snapshot = SearchSnapshot.of(entries, SearchGeneration.INITIAL);
        entries.clear();
        assertEquals(1, snapshot.size());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.entries().clear());
        assertThrows(UnsupportedOperationException.class, () -> entry.fields().clear());
        assertEquals(List.of("elytra"), ItemMatcher.search(snapshot, ItemQuery.of("asas"), false).matches()
                .stream().map(match -> match.entry().host()).toList());
    }

    @Test
    void generationsTellStaleSnapshots() {
        SearchGeneration built = SearchGeneration.INITIAL;
        SearchSnapshot<String> snapshot = SearchSnapshot.of(List.of(), built);
        assertTrue(snapshot.isCurrent(built));
        SearchGeneration reloaded = built.nextResources();
        SearchGeneration hostChanged = built.nextHost();
        assertFalse(snapshot.isCurrent(reloaded), "a language or alias reload makes it stale");
        assertFalse(snapshot.isCurrent(hostChanged), "explicit host invalidation makes it stale");
        assertNotEquals(reloaded, hostChanged);
        assertEquals(new SearchGeneration(1, 1), reloaded.nextHost());
    }

    @Test
    void languageSwitchNeedsANewSnapshot() {
        // C42 analogue: after switching to English the pt_br names and aliases are gone from the new snapshot.
        AliasCatalog aliases = CorpusFixture.shippedAliases();
        SearchGeneration ptBr = SearchGeneration.INITIAL;
        SearchSnapshot<String> before = CorpusFixture.snapshot("pt_br", aliases, ptBr);
        SearchGeneration english = ptBr.nextResources();
        assertFalse(before.isCurrent(english));
        SearchSnapshot<String> after = CorpusFixture.snapshot("en_us", aliases, english);
        assertTrue(ItemMatcher.search(after, ItemQuery.of("pederneira"), false).isEmpty());
        assertTrue(ItemMatcher.search(after, ItemQuery.of("isqueiro"), false).isEmpty());
        assertFalse(ItemMatcher.search(before, ItemQuery.of("pederneira"), false).isEmpty());
    }

    @Test
    void equalInputsGiveEqualResults() {
        AliasCatalog aliases = CorpusFixture.shippedAliases();
        SearchSnapshot<String> a = CorpusFixture.snapshot("pt_br", aliases, SearchGeneration.INITIAL);
        SearchSnapshot<String> b = CorpusFixture.snapshot("pt_br", aliases, SearchGeneration.INITIAL);
        for (String query : new String[] {"maca", "elyrta", "torch"}) {
            List<SearchMatch<String>> left = ItemMatcher.search(a, ItemQuery.of(query), false).matches();
            List<SearchMatch<String>> right = ItemMatcher.search(b, ItemQuery.of(query), false).matches();
            assertEquals(left.size(), right.size());
            for (int i = 0; i < left.size(); i++) {
                assertEquals(left.get(i).entry().host(), right.get(i).entry().host());
                assertEquals(left.get(i).tier(), right.get(i).tier());
                assertEquals(left.get(i).hostIndex(), right.get(i).hostIndex());
            }
        }
    }

    @Test
    void emptyAndDuplicateFields() {
        SearchEntry<String> entry = SearchEntry.of("x", "mymod:x", java.util.Arrays.asList(null, " ", "Cobre"),
                "COBRE", List.of("cobre", "Cóbre"));
        assertEquals(2, entry.fields().size(), "blank and null skipped; same text kept once; Cóbre differs unfolded");
        assertEquals(FieldKind.LOCAL, entry.fields().getFirst().kind());
        assertThrows(NullPointerException.class, () -> SearchEntry.of(null, "a:b", List.of(), null, List.of()));
    }
}
