package unified.qol.search;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The prepared, folded fields of one searchable entry (a binding's name, category and key; a sound's name and id).
 *
 * <p>Immutable. The consumer that builds it owns it and keeps it with the data it describes, rebuilding it only when
 * that data or its translated labels change (a new snapshot, a language reload). There is no global cache. Field order
 * is the consumer's, so it can also test a single field with {@link #field}. Equal when the folded fields are equal.
 */
public final class SearchableText {
    public static final SearchableText EMPTY = new SearchableText(List.of());

    private final List<String> fields;

    private SearchableText(List<String> fields) {
        this.fields = fields;
    }

    /** Folds each field once ({@link SearchText#fold}); a null field becomes empty and keeps its position. */
    public static SearchableText of(@Nullable String... fields) {
        List<String> folded = new ArrayList<>(fields.length);
        for (String field : fields) {
            folded.add(SearchText.fold(field));
        }
        return new SearchableText(List.copyOf(folded));
    }

    /** As {@link #of(String...)}, from a collection. */
    public static SearchableText of(Collection<? extends @Nullable String> fields) {
        List<String> folded = new ArrayList<>(fields.size());
        for (String field : fields) {
            folded.add(SearchText.fold(field));
        }
        return new SearchableText(List.copyOf(folded));
    }

    /** The number of fields, including empty ones. */
    public int size() {
        return fields.size();
    }

    /** The folded text of field {@code index}, in the order given to {@link #of}; empty for a null or blank field. */
    public String field(int index) {
        return fields.get(index);
    }

    /** Whether {@code foldedTerm} occurs inside any one field. A term never spans two fields. */
    public boolean contains(String foldedTerm) {
        for (int i = 0; i < fields.size(); i++) { // indexed: called per slot and per term, no iterator allocation
            if (fields.get(i).contains(foldedTerm)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof SearchableText text && text.fields.equals(fields);
    }

    @Override
    public int hashCode() {
        return fields.hashCode();
    }

    @Override
    public String toString() {
        return "SearchableText" + fields;
    }
}
