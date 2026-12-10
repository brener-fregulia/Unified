package unified.qol.search.match;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

/**
 * Unified Search matching (unified-search-v1.md §5): strong tiers, then a conservative fuzzy fallback.
 *
 * <p><b>Strong.</b> An entry matches when every term matches some field (different terms may match different fields,
 * so "picareta diamond" finds "Picareta de Diamante" through its English name). Per term the best match wins: exact
 * field, then word prefix, then substring, each preferring the lower-case form with diacritics over the folded form.
 * The entry's tier is its weakest term's tier; it counts as folded when any term needed folding.
 *
 * <p><b>Fuzzy fallback</b> (Q-USR4 [Approved 2026-12-10], refined by the PO in the US0 review): runs only when the
 * host found nothing and no eligible entry matched strongly, judged over the whole eligible set, never per entry.
 * Then a term may match a whole word of a field within its edit bound ({@link BoundedEditDistance}); every term must
 * still match, strongly or fuzzily, and a term of three characters or fewer never matches fuzzily. No prefix-fuzzy.
 *
 * <p><b>Eligibility.</b> {@code eligible} tells which snapshot positions the host may show now (the recipe book: a
 * known collection that passes the craftable filter). Only eligible entries match, and only they decide whether the
 * fallback runs, so an unknown or filtered recipe can neither appear nor suppress a fuzzy result. The adapter computes
 * {@code hostHasResults} over the same eligible set.
 *
 * <p>Pure, deterministic and allocation-light; one pass over the snapshot per call.
 */
public final class ItemMatcher {
    private static final IntPredicate ALL = index -> true;
    private static final MatchTier[] TIERS = MatchTier.values();
    // Per term: 2 * tier + 1 when folded; lower is better. NONE: no strong match.
    private static final int NONE = Integer.MAX_VALUE;

    private ItemMatcher() {
    }

    /** {@link #search(SearchSnapshot, ItemQuery, boolean, IntPredicate)} with every entry eligible. */
    public static <K> SearchResult<K> search(SearchSnapshot<K> snapshot, ItemQuery query, boolean hostHasResults) {
        return search(snapshot, query, hostHasResults, ALL);
    }

    /**
     * The Unified matches for {@code query}: the strong matches if there are any; otherwise, when
     * {@code hostHasResults} is false, the fuzzy fallback; otherwise none. An empty query matches nothing.
     *
     * @param hostHasResults whether the host's native search found anything among the eligible entries
     */
    public static <K> SearchResult<K> search(SearchSnapshot<K> snapshot, ItemQuery query, boolean hostHasResults,
            IntPredicate eligible) {
        List<SearchMatch<K>> strong = strongMatches(snapshot, query, eligible);
        if (!strong.isEmpty()) {
            return new SearchResult<>(strong, false);
        }
        if (hostHasResults || query.isEmpty()) {
            return SearchResult.empty();
        }
        return new SearchResult<>(fuzzyMatches(snapshot, query, eligible), true);
    }

    /** The strong matches among eligible entries, ranked. */
    public static <K> List<SearchMatch<K>> strongMatches(SearchSnapshot<K> snapshot, ItemQuery query,
            IntPredicate eligible) {
        List<SearchMatch<K>> out = new ArrayList<>();
        if (query.isEmpty()) {
            return out;
        }
        List<ItemQuery.Term> terms = query.terms();
        List<SearchEntry<K>> entries = snapshot.entries();
        for (int index = 0; index < entries.size(); index++) {
            if (!eligible.test(index)) {
                continue;
            }
            SearchEntry<K> entry = entries.get(index);
            int worstTier = -1;
            boolean folded = false;
            for (int t = 0; t < terms.size(); t++) {
                int rank = bestRank(entry, terms.get(t));
                if (rank == NONE) {
                    worstTier = -1;
                    break;
                }
                worstTier = Math.max(worstTier, rank >> 1);
                folded |= (rank & 1) != 0;
            }
            if (worstTier >= 0) {
                out.add(new SearchMatch<>(entry, index, TIERS[worstTier], folded, 0));
            }
        }
        out.sort(SearchMatch.RANKING);
        return out;
    }

    /**
     * Entries that match with at least one term fuzzy, ranked by total edits then host order. Does not apply the
     * fallback rule; {@link #search} does.
     */
    static <K> List<SearchMatch<K>> fuzzyMatches(SearchSnapshot<K> snapshot, ItemQuery query, IntPredicate eligible) {
        List<SearchMatch<K>> out = new ArrayList<>();
        List<ItemQuery.Term> terms = query.terms();
        int[][] termPoints = new int[terms.size()][];
        boolean anyFuzzyTerm = false;
        for (int t = 0; t < terms.size(); t++) {
            termPoints[t] = terms.get(t).codePoints();
            anyFuzzyTerm |= terms.get(t).maxEdits() > 0;
        }
        if (!anyFuzzyTerm) {
            return out; // every term is too short for fuzzy matching
        }
        List<SearchEntry<K>> entries = snapshot.entries();
        for (int index = 0; index < entries.size(); index++) {
            if (!eligible.test(index)) {
                continue;
            }
            SearchEntry<K> entry = entries.get(index);
            int total = 0;
            boolean anyFuzzy = false;
            for (int t = 0; t < terms.size() && total >= 0; t++) {
                ItemQuery.Term term = terms.get(t);
                if (bestRank(entry, term) != NONE) {
                    continue; // strong for this term: no distance needed
                }
                int edits = term.maxEdits() == 0 ? -1 : closestWord(entry, termPoints[t], term.maxEdits());
                if (edits < 0) {
                    total = -1;
                } else {
                    total += edits;
                    anyFuzzy = true;
                }
            }
            if (total >= 0 && anyFuzzy) {
                out.add(new SearchMatch<>(entry, index, MatchTier.FUZZY, true, total));
            }
        }
        out.sort(SearchMatch.RANKING);
        return out;
    }

    /** The smallest OSA distance from {@code term} to a whole word of a field, or -1 when none is within the bound. */
    private static int closestWord(SearchEntry<?> entry, int[] term, int max) {
        int best = max + 1;
        List<SearchField> fields = entry.fields();
        for (int f = 0; f < fields.size() && best > 1; f++) {
            SearchField field = fields.get(f);
            for (int w = 0; w < field.wordCount(); w++) {
                int[] word = field.word(w);
                if (Math.abs(word.length - term.length) > max) {
                    continue; // rejected before any distance work
                }
                int distance = BoundedEditDistance.osa(term, word, Math.min(max, best - 1));
                if (distance < best) {
                    best = distance;
                }
            }
        }
        return best <= max ? best : -1;
    }

    /** The best per-term rank over the entry's fields, or {@link #NONE}. */
    private static int bestRank(SearchEntry<?> entry, ItemQuery.Term term) {
        int best = NONE;
        List<SearchField> fields = entry.fields();
        for (int f = 0; f < fields.size() && best > 0; f++) {
            SearchField field = fields.get(f);
            int unfolded = tier(field.unfolded(), term.unfolded());
            if (unfolded >= 0) {
                best = Math.min(best, unfolded << 1);
            }
            int folded = tier(field.folded(), term.folded());
            if (folded >= 0) {
                best = Math.min(best, (folded << 1) | 1);
            }
        }
        return best;
    }

    /** 0 exact, 1 word prefix, 2 substring, -1 no match. */
    private static int tier(String field, String term) {
        if (field.equals(term)) {
            return 0;
        }
        int at = field.indexOf(term);
        if (at < 0) {
            return -1;
        }
        while (at >= 0) {
            if (at == 0 || SearchField.isWordSeparator(field.charAt(at - 1))) {
                return 1;
            }
            at = field.indexOf(term, at + 1);
        }
        return 2;
    }
}
