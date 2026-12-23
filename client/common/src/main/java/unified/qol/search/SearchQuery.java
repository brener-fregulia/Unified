package unified.qol.search;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A search query in its folded form, made once each time the player's text changes.
 *
 * <p>{@link #text} is the whole query folded by {@link SearchText#fold} (so surrounding and repeated whitespace is
 * gone); {@link #terms} are its space-separated words. Two match rules exist, both plain substring tests (no regular
 * expressions, no query language):
 * <ul>
 *   <li>{@link #matchesAll}: every term occurs in some field (AND of words, any order). The default for new
 *       searches.</li>
 *   <li>{@link #matchesPhrase}: the whole text occurs inside one field.</li>
 * </ul>
 *
 * <p>An empty query matches everything with either rule; consumers decide what an empty query shows. Matching is
 * pure, so results depend only on the query and the prepared fields; ordering stays with the consumer. Immutable;
 * equal when the folded text is equal.
 */
public final class SearchQuery {
    public static final SearchQuery EMPTY = new SearchQuery("", List.of());

    private final String text;
    private final List<String> terms;

    private SearchQuery(String text, List<String> terms) {
        this.text = text;
        this.terms = terms;
    }

    /** Folds {@code raw}; the empty query for null, empty or blank text. */
    public static SearchQuery of(@Nullable String raw) {
        String text = SearchText.fold(raw);
        // Folded text has single spaces and no leading or trailing space, so no term is empty.
        return text.isEmpty() ? EMPTY : new SearchQuery(text, List.of(text.split(" ")));
    }

    public String text() {
        return text;
    }

    public List<String> terms() {
        return terms;
    }

    public boolean isEmpty() {
        return text.isEmpty();
    }

    public boolean matchesAll(SearchableText fields) {
        for (int i = 0; i < terms.size(); i++) { // indexed: called per slot or row, no iterator allocation
            if (!fields.contains(terms.get(i))) {
                return false;
            }
        }
        return true;
    }

    public boolean matchesPhrase(SearchableText fields) {
        return fields.contains(text);
    }

    /**
     * The rest of the query after {@code prefix} (compared folded, so {@code KEY:} equals {@code key:}), as its own
     * query; null when the query does not start with it. Used for consumer-defined filters such as Keyboard Map's
     * {@code key:}.
     */
    public @Nullable SearchQuery afterPrefix(String prefix) {
        String folded = SearchText.fold(prefix);
        return !folded.isEmpty() && text.startsWith(folded) ? of(text.substring(folded.length())) : null;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof SearchQuery query && query.text.equals(text);
    }

    @Override
    public int hashCode() {
        return text.hashCode();
    }

    @Override
    public String toString() {
        return "SearchQuery[" + text + "]";
    }
}
