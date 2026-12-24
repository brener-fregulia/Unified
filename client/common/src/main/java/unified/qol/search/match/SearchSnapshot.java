package unified.qol.search.match;

import java.util.List;
import java.util.Objects;

/**
 * The prepared entries of one host list at one {@link SearchGeneration} (unified-search-v1.md §9). Entry order is the
 * host's order (the creative search tab's, the recipe book tab's) and is the final tie-breaker of every ranking.
 * Built once, on the first plain-text query after the generation changed, then searched for every keystroke; replaced
 * whole, never edited. The entry list is copied, so changing the caller's list afterwards changes nothing here.
 */
public final class SearchSnapshot<K> {
    private final List<SearchEntry<K>> entries;
    private final SearchGeneration generation;

    private SearchSnapshot(List<SearchEntry<K>> entries, SearchGeneration generation) {
        this.entries = entries;
        this.generation = generation;
    }

    public static <K> SearchSnapshot<K> of(List<SearchEntry<K>> entries, SearchGeneration generation) {
        return new SearchSnapshot<>(List.copyOf(entries), Objects.requireNonNull(generation, "generation"));
    }

    /** The entries in host order, unmodifiable. */
    public List<SearchEntry<K>> entries() {
        return entries;
    }

    public int size() {
        return entries.size();
    }

    public SearchGeneration generation() {
        return generation;
    }

    /** Whether this snapshot was built for {@code current}; a stale snapshot must be rebuilt before searching. */
    public boolean isCurrent(SearchGeneration current) {
        return generation.equals(current);
    }
}
