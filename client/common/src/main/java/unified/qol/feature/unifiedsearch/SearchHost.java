package unified.qol.feature.unifiedsearch;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import unified.qol.search.match.SearchEntry;
import unified.qol.search.match.SearchGeneration;
import unified.qol.search.match.SearchSnapshot;

/**
 * One search host's prepared entries (unified-search-v1.md §9). The host reports each authoritative change of its
 * entries ({@link #changed}), which advances its generation and drops the snapshot; nothing here compares lists,
 * sizes or identities to guess a change. The snapshot is built lazily, on the first query that needs it, for the
 * current resource generation and host generation, and reused only while both are unchanged
 * ({@link SearchSnapshot#isCurrent}).
 *
 * <p>Render thread only (the hosts' change events and searches run there); no worker, no lock.
 *
 * @param <K> the host's entry
 * @param <L> the language data the entries are prepared with
 */
final class SearchHost<K, L> {
    private long generation;
    private @Nullable Function<L, List<SearchEntry<K>>> builder;
    private @Nullable SearchSnapshot<K> snapshot;

    /** The host's entries changed; {@code builder} prepares the new ones for given language data. */
    void changed(Function<L, List<SearchEntry<K>>> builder) {
        this.builder = Objects.requireNonNull(builder, "builder");
        generation++;
        snapshot = null;
    }

    /** Forgets the prepared snapshot (feature switched, disconnect); the next query builds a new one. */
    void drop() {
        snapshot = null;
    }

    long generation() {
        return generation;
    }

    /**
     * The snapshot for {@code resourceGeneration}, built with {@code language} if the current one is missing or
     * stale; null before the host has reported any entries.
     */
    @Nullable SearchSnapshot<K> snapshot(long resourceGeneration, L language) {
        SearchGeneration current = new SearchGeneration(resourceGeneration, generation);
        SearchSnapshot<K> s = snapshot;
        if (s != null && s.isCurrent(current)) {
            return s;
        }
        Function<L, List<SearchEntry<K>>> b = builder;
        if (b == null) {
            return null;
        }
        s = SearchSnapshot.of(b.apply(language), current);
        snapshot = s;
        return s;
    }
}
