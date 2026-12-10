package unified.qol.search.match;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntPredicate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import unified.qol.search.alias.AliasCatalog;

/** Matching rules beyond the corpus (unified-search-v1.md §5, §14 refinements). */
class ItemMatcherTest {
    private static final SearchSnapshot<String> PT_BR =
            CorpusFixture.snapshot("pt_br", CorpusFixture.shippedAliases(), SearchGeneration.INITIAL);

    private static List<String> hosts(SearchResult<String> result) {
        return result.matches().stream().map(match -> match.entry().host()).toList();
    }

    private static SearchResult<String> search(String query, boolean hostHasResults) {
        return ItemMatcher.search(PT_BR, ItemQuery.of(query), hostHasResults);
    }

    @Test
    void fuzzyRunsOnlyWhenNothingElseMatched() {
        SearchResult<String> neither = search("elyrta", false);
        assertTrue(neither.fuzzy(), "no strong and no native result: fallback eligible");
        assertEquals(List.of("minecraft:elytra"), hosts(neither));

        SearchResult<String> nativeFound = search("elyrta", true);
        assertTrue(nativeFound.isEmpty(), "the host found something: no fuzzy noise added");
        assertFalse(nativeFound.fuzzy());

        SearchResult<String> strong = search("copper", false);
        assertFalse(strong.fuzzy(), "strong results suppress fuzzy for the whole set");
        assertFalse(hosts(strong).contains("minecraft:hopper"));

        SearchResult<String> strongWithNative = search("elytra", true);
        assertEquals(List.of("minecraft:elytra"), hosts(strongWithNative),
                "native results never suppress strong Unified matches");
    }

    @Test
    void fuzzyNeedsEveryTerm() {
        assertTrue(search("picareta xyzzyq", false).isEmpty(), "a term may not be skipped");
        assertTrue(search("pickaxe dia", false).matches().stream()
                .allMatch(match -> match.tier() != MatchTier.FUZZY), "dia is a strong prefix, no fuzzy");
        assertTrue(search("diamnate xyz", false).isEmpty(), "a short unmatched term cannot become fuzzy");
        assertTrue(search("bwo arco", false).isEmpty());
    }

    @Test
    void strongTiersAndRanking() {
        List<SearchMatch<String>> matches = search("diamante", false).matches();
        assertEquals("minecraft:diamond", matches.getFirst().entry().host(), "exact local name first");
        assertEquals(MatchTier.EXACT, matches.getFirst().tier());
        assertTrue(matches.stream().skip(1).allMatch(match -> match.tier() == MatchTier.WORD_PREFIX));
        assertEquals(MatchTier.SUBSTRING, search("itros", false).matches().getFirst().tier());
        for (int i = 1; i < matches.size(); i++) {
            assertTrue(SearchMatch.RANKING.compare(matches.get(i - 1), matches.get(i)) < 0, "strictly ordered");
        }
    }

    @Test
    void englishIsNotRankedBelowTheActiveLanguage() {
        // "flint": the English name of Flint is exact; Flint and Steel only starts with it.
        assertEquals(List.of("minecraft:flint", "minecraft:flint_and_steel"), hosts(search("flint", false)));
        SearchMatch<String> elytra = search("elytra", false).matches().getFirst();
        assertEquals(MatchTier.EXACT, elytra.tier());
        assertFalse(elytra.folded());
    }

    @Test
    void multilingualFields() {
        SearchEntry<String> renamed = SearchEntry.of("renamed", "minecraft:diamond_sword",
                List.of("Espada de Diamante", "Excalibur"), "Diamond Sword", List.of());
        SearchEntry<String> noEnglish = SearchEntry.of("literal", "mymod:thing", List.of("Coisa"), null, List.of());
        SearchEntry<String> same = SearchEntry.of("same", "minecraft:totem", List.of("Totem"), "Totem", List.of());
        SearchEntry<String> japanese = SearchEntry.of("ja", "minecraft:diamond", List.of("ダイヤモンド"), "Diamond",
                List.of());
        SearchSnapshot<String> snapshot = SearchSnapshot.of(List.of(renamed, noEnglish, same, japanese),
                SearchGeneration.INITIAL);
        assertEquals(3, renamed.fields().size(), "hover name, item name and English");
        assertEquals(1, noEnglish.fields().size(), "missing English is fine");
        assertEquals(1, same.fields().size(), "English equal to the local name is not repeated");
        assertEquals(List.of("renamed"), hosts(ItemMatcher.search(snapshot, ItemQuery.of("excalibur"), false)));
        assertEquals(List.of("renamed"), hosts(ItemMatcher.search(snapshot, ItemQuery.of("espada sword"), false)));
        assertEquals(List.of("literal"), hosts(ItemMatcher.search(snapshot, ItemQuery.of("coisa"), false)));
        assertEquals(List.of("ja", "renamed"), hosts(ItemMatcher.search(snapshot, ItemQuery.of("diamond"), false)));
        assertEquals(List.of("ja"), hosts(ItemMatcher.search(snapshot, ItemQuery.of("ダイヤ"), false)));
    }

    @Test
    void identifiersAreNotPlainTextFields() {
        assertTrue(search("flint_and_steel", false).isEmpty(), "ids stay with the host's ':' syntax (Q-USR5)");
        assertTrue(search("minecraft:elytra", false).isEmpty());
    }

    @Test
    void aliasesFollowTheActiveLanguage() {
        SearchSnapshot<String> english =
                CorpusFixture.snapshot("en_us", CorpusFixture.shippedAliases(), SearchGeneration.INITIAL);
        assertTrue(ItemMatcher.search(english, ItemQuery.of("isqueiro"), false).isEmpty(), "pt_br alias only");
        assertEquals(List.of("minecraft:flint_and_steel"), hosts(search("isqueir", false)), "alias prefix");
    }

    @Test
    void eligibilityLimitsMatchesAndTheFallbackDecision() {
        int flintAndSteel = indexOf("minecraft:flint_and_steel");
        int elytra = indexOf("minecraft:elytra");
        IntPredicate notFlintAndSteel = index -> index != flintAndSteel;
        assertTrue(ItemMatcher.search(PT_BR, ItemQuery.of("isqueiro"), false, notFlintAndSteel).isEmpty(),
                "an unknown or filtered recipe never appears (C40 analogue)");
        // An ineligible entry that would match strongly does not suppress the fuzzy fallback for eligible ones.
        SearchEntry<String> strongButHidden = SearchEntry.of("hidden", "minecraft:x", List.of("Elyrta"), null,
                List.of());
        List<SearchEntry<String>> entries = new ArrayList<>(PT_BR.entries());
        entries.add(strongButHidden);
        SearchSnapshot<String> withHidden = SearchSnapshot.of(entries, SearchGeneration.INITIAL);
        int hidden = entries.size() - 1;
        SearchResult<String> result = ItemMatcher.search(withHidden, ItemQuery.of("elyrta"), false,
                index -> index != hidden);
        assertTrue(result.fuzzy());
        assertEquals(List.of("minecraft:elytra"), hosts(result));
        assertTrue(ItemMatcher.search(PT_BR, ItemQuery.of("elyrta"), false, index -> index != elytra).isEmpty());
    }

    @Test
    void nativeResultsKeepTheirPlaceWhenAdapterMerges() {
        // The adapter contract (§4.1): native results first in native order, then Unified-only matches.
        List<String> nativeResults = List.of("minecraft:diamond_pickaxe", "minecraft:iron_pickaxe");
        SearchResult<String> unified = search("pickaxe", !nativeResults.isEmpty());
        List<String> merged = new ArrayList<>(nativeResults);
        for (SearchMatch<String> match : unified.matches()) {
            if (!merged.contains(match.entry().host())) {
                merged.add(match.entry().host());
            }
        }
        assertEquals(nativeResults, merged.subList(0, 2), "never removed or reordered");
        assertTrue(merged.contains("minecraft:golden_pickaxe"));
        assertFalse(unified.fuzzy());
    }

    @Test
    void queryPreparation() {
        assertTrue(ItemQuery.of(null).isEmpty());
        assertTrue(ItemQuery.of("  \t").isEmpty());
        assertTrue(ItemQuery.of("́").isEmpty(), "a lone diacritic folds to nothing");
        assertEquals(1, ItemQuery.of("torch TORCH Torch").terms().size(), "repeated terms collapse");
        ItemQuery query = ItemQuery.of("  Maçã Dourada ");
        assertEquals(List.of("maçã", "dourada"), query.terms().stream().map(ItemQuery.Term::unfolded).toList());
        assertEquals(List.of("maca", "dourada"), query.terms().stream().map(ItemQuery.Term::folded).toList());
        assertEquals(List.of(1, 1), query.terms().stream().map(ItemQuery.Term::maxEdits).toList());
        assertEquals(0, ItemQuery.of("😀😃🎵").terms().getFirst().maxEdits(), "three code points: no fuzzy");
        assertEquals(1, ItemQuery.of("😀😃🎵🎶").terms().getFirst().maxEdits(), "four code points, not eight units");
        assertTrue(search("", false).isEmpty());
        assertTrue(search("   ", false).isEmpty());
    }

    @Test
    void punctuationAndWords() {
        SearchEntry<String> lantern = SearchEntry.of("jack", "minecraft:jack_o_lantern", List.of("Jack o'Lantern"),
                null, List.of());
        SearchEntry<String> hyphen = SearchEntry.of("tnt", "mymod:x", List.of("Super-Explosivo"), null, List.of());
        SearchSnapshot<String> snapshot = SearchSnapshot.of(List.of(lantern, hyphen), SearchGeneration.INITIAL);
        assertEquals(MatchTier.WORD_PREFIX,
                ItemMatcher.search(snapshot, ItemQuery.of("lantern"), false).matches().getFirst().tier());
        assertEquals(MatchTier.WORD_PREFIX,
                ItemMatcher.search(snapshot, ItemQuery.of("explosivo"), false).matches().getFirst().tier());
        assertEquals(List.of("jack"), hosts(ItemMatcher.search(snapshot, ItemQuery.of("lantren"), false)),
                "fuzzy compares whole words split at apostrophes");
    }

    @Test
    void variantsSharingAnIdStayDistinct() {
        SearchEntry<String> sharpness = SearchEntry.of("book#sharpness", "minecraft:enchanted_book",
                List.of("Livro Encantado"), "Enchanted Book", List.of());
        SearchEntry<String> mending = SearchEntry.of("book#mending", "minecraft:enchanted_book",
                List.of("Livro Encantado"), "Enchanted Book", List.of());
        SearchSnapshot<String> snapshot = SearchSnapshot.of(List.of(sharpness, mending), SearchGeneration.INITIAL);
        assertEquals(List.of("book#sharpness", "book#mending"),
                hosts(ItemMatcher.search(snapshot, ItemQuery.of("livro encantado"), false)));
    }

    @Test
    void deterministic() {
        for (String query : new String[] {"maca", "diamante", "elyrta", "picareta diamnate", "copper", "torch"}) {
            SearchSnapshot<String> rebuilt =
                    CorpusFixture.snapshot("pt_br", CorpusFixture.shippedAliases(), SearchGeneration.INITIAL);
            assertEquals(search(query, false), search(query, false), query + ": same snapshot, same result");
            assertEquals(hosts(search(query, false)), hosts(ItemMatcher.search(rebuilt, ItemQuery.of(query), false)),
                    query);
        }
    }

    @Test
    @Timeout(120) // a safety net against non-termination, not a performance budget
    void largeSyntheticSetIsCorrectAndStable() {
        List<SearchEntry<String>> entries = new ArrayList<>();
        String[] words = {"bloco", "picareta", "espada", "diamante", "ferro", "cobre", "vidro", "tocha", "maçã",
                "élitros", "gelo", "balde"};
        for (int i = 0; i < 10_000; i++) {
            String local = words[i % words.length] + " " + words[(i / words.length) % words.length] + " " + i;
            String english = "item " + Integer.toString(i, 36);
            entries.add(SearchEntry.of("e" + i, "test:item_" + i, List.of(local), english, List.of()));
        }
        SearchSnapshot<String> snapshot = SearchSnapshot.of(entries, SearchGeneration.INITIAL);
        for (String query : new String[] {"picareta diamante", "maca", "elitros gelo", "picaretta", "zzzz", "item 7"}) {
            SearchResult<String> first = ItemMatcher.search(snapshot, ItemQuery.of(query), false);
            SearchResult<String> second = ItemMatcher.search(snapshot, ItemQuery.of(query), false);
            assertEquals(hosts(first), hosts(second), query);
            assertEquals(first.matches().size(), new HashSet<>(hosts(first)).size(), "no duplicates");
            for (int i = 1; i < first.matches().size(); i++) {
                assertTrue(SearchMatch.RANKING.compare(first.matches().get(i - 1), first.matches().get(i)) < 0);
            }
        }
        SearchResult<String> pickaxeDiamond = ItemMatcher.search(snapshot, ItemQuery.of("picareta diamante"), false);
        Set<String> expected = new HashSet<>();
        for (SearchEntry<String> entry : entries) {
            String text = entry.fields().getFirst().folded();
            if (text.contains("picareta") && text.contains("diamante")) {
                expected.add(entry.host());
            }
        }
        assertEquals(expected, new HashSet<>(hosts(pickaxeDiamond)));
        SearchResult<String> typo = ItemMatcher.search(snapshot, ItemQuery.of("picaretta"), false);
        assertTrue(typo.fuzzy() && !typo.isEmpty(), "fuzzy fallback over a large set");
        assertTrue(ItemMatcher.search(snapshot, ItemQuery.of("picaretta"), true).isEmpty());
        assertTrue(ItemMatcher.search(snapshot, ItemQuery.of("zzzz"), false).isEmpty());
    }

    private static int indexOf(String id) {
        List<SearchEntry<String>> entries = PT_BR.entries();
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).host().equals(id)) {
                return i;
            }
        }
        throw new AssertionError(id);
    }
}
