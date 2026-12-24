package unified.qol.feature.unifiedsearch;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import unified.qol.search.item.ItemQuerySyntax;
import unified.qol.search.match.ItemMatcher;
import unified.qol.search.match.ItemQuery;
import unified.qol.search.match.SearchResult;
import unified.qol.search.match.SearchSnapshot;

/**
 * Which displayed item names Unified Search finds for one search term of a recipe viewer (unified-search-v1.md §17).
 * The viewer keeps its own grammar and splits the text itself; this sees single terms. Immutable data and a concurrent
 * cache: REI asks from its search threads.
 */
final class TermNames {
    /** Every prefix typed is a term; far more than one search needs, few enough to forget nothing useful. */
    private static final int CACHED_TERMS = 256;

    private record Found(Set<String> names, boolean fuzzy) {
    }

    private final SearchSnapshot<String> snapshot;
    private final Map<String, Found> cache = new ConcurrentHashMap<>();

    /** @param snapshot entries hosted by their {@link #key} */
    TermNames(SearchSnapshot<String> snapshot) {
        this.snapshot = snapshot;
    }

    /**
     * The name's form both sides compare: lower case whatever locale the viewer lowered it with (Turkish has a dotted
     * and a dotless i).
     */
    static String key(String name) {
        return name.toLowerCase(Locale.ROOT).replace('ı', 'i').replace("i\u0307", "i");
    }

    /**
     * Name keys Unified Search finds for {@code term}. Nothing for identifiers and tags, which stay the viewer's, and
     * for a term with a space, which only a quoted, literal phrase can have (§4.4). A typo is forgiven only when
     * neither Unified nor the viewer found anything.
     */
    Set<String> find(String term, boolean viewerHasResults) {
        if (term.chars().anyMatch(Character::isWhitespace)
                || !ItemQuerySyntax.isPlainText(term)) {
            return Set.of();
        }
        if (cache.size() >= CACHED_TERMS) {
            cache.clear();
        }
        Found found = cache.computeIfAbsent(term, t -> {
            SearchResult<String> result = ItemMatcher.search(snapshot, ItemQuery.of(t), false);
            return new Found(result.matches().stream().map(m -> m.entry().host())
                    .collect(Collectors.toUnmodifiableSet()), result.fuzzy());
        });
        return found.fuzzy() && viewerHasResults ? Set.of() : found.names();
    }
}
