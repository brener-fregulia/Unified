package unified.qol.search.match;

import java.util.List;

/**
 * The entries Unified Search adds, ranked by {@link SearchMatch#RANKING}, and whether they came from the fuzzy
 * fallback. The host's own results are not in here: the adapter keeps them first and in their order, and appends
 * these (creative inventory) or adds them to its match set (recipe book).
 */
public record SearchResult<K>(List<SearchMatch<K>> matches, boolean fuzzy) {
    public SearchResult {
        matches = List.copyOf(matches);
    }

    public static <K> SearchResult<K> empty() {
        return new SearchResult<>(List.of(), false);
    }

    public boolean isEmpty() {
        return matches.isEmpty();
    }
}
