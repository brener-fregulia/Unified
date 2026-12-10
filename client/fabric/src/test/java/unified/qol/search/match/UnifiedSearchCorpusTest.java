package unified.qol.search.match;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import unified.qol.search.alias.AliasCatalog;

/** Runs every "unit" case of the regression corpus (unified-search-v1.md §13.2) against the fixture names. */
class UnifiedSearchCorpusTest {
    private static final AliasCatalog ALIASES = CorpusFixture.shippedAliases();
    private static final Map<String, SearchSnapshot<String>> SNAPSHOTS = new HashMap<>();

    private static List<String[]> cases() {
        List<String[]> rows = CorpusFixture.rows("/unified-search/corpus/cases.tsv");
        return rows.subList(1, rows.size());
    }

    @Test
    void everyCaseIdIsPresentOnce() {
        Set<String> ids = new LinkedHashSet<>();
        for (String[] row : cases()) {
            assertEquals(9, row.length, "columns of " + row[0]);
            assertTrue(ids.add(row[0]), "duplicate " + row[0]);
            assertTrue(Set.of("unit", "game").contains(row[7]), row[0]);
        }
        for (int i = 1; i <= 42; i++) {
            assertTrue(ids.contains(String.format("C%02d", i)), "missing C" + i);
        }
    }

    @TestFactory
    Stream<DynamicTest> unitCases() {
        return cases().stream().filter(row -> row[7].equals("unit"))
                .map(row -> DynamicTest.dynamicTest(row[0] + " " + row[2].strip() + " (" + row[8] + ")",
                        () -> check(row)));
    }

    private static void check(String[] row) {
        String language = row[1];
        SearchSnapshot<String> snapshot = SNAPSHOTS.computeIfAbsent(language,
                key -> CorpusFixture.snapshot(key, ALIASES, SearchGeneration.INITIAL));
        SearchResult<String> result = ItemMatcher.search(snapshot, ItemQuery.of(row[2]), false);
        List<String> found = new ArrayList<>();
        result.matches().forEach(match -> found.add(match.entry().host()));
        String message = row[0] + " '" + row[2] + "' found " + found;
        switch (row[3]) {
            case "strong" -> assertTrue(!result.fuzzy() && !found.isEmpty(), message);
            case "fuzzy" -> assertTrue(result.fuzzy() && !found.isEmpty(), message);
            case "empty" -> assertTrue(found.isEmpty(), message);
            default -> throw new AssertionError("bad expect column " + row[3]);
        }
        List<String> include = CorpusFixture.ids(row[4]);
        assertTrue(found.containsAll(include), message);
        switch (row[5]) {
            case "exact" -> assertEquals(include, found, message);
            case "ordered" -> assertEquals(include, found.stream().filter(include::contains).toList(), message);
            case "any" -> { }
            default -> throw new AssertionError("bad order column " + row[5]);
        }
        for (String excluded : CorpusFixture.ids(row[6])) {
            assertFalse(found.contains(excluded), message + " must not contain " + excluded);
        }
        assertEquals(found.size(), new LinkedHashSet<>(found).size(), message + ": no duplicates");
    }
}
