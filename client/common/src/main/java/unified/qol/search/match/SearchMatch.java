package unified.qol.search.match;

import java.util.Comparator;

/**
 * One matched entry: its position in the snapshot (host order), its tier, whether some term needed accent folding,
 * and, for a fuzzy match, the total edits over its terms (0 for strong matches).
 */
public record SearchMatch<K>(SearchEntry<K> entry, int hostIndex, MatchTier tier, boolean folded, int edits) {
    /**
     * The ranking (unified-search-v1.md §5.2–§5.4): tier (exact, word prefix, substring, fuzzy); then matches that
     * needed no accent folding before those that did; then fewer edits; then host order. Host order is unique within
     * a snapshot, so the order is total and depends on nothing else (no hashing, time or identity).
     */
    public static final Comparator<SearchMatch<?>> RANKING = Comparator
            .<SearchMatch<?>, MatchTier>comparing(SearchMatch::tier)
            .thenComparing(SearchMatch::folded)
            .thenComparingInt(SearchMatch::edits)
            .thenComparingInt(SearchMatch::hostIndex);
}
