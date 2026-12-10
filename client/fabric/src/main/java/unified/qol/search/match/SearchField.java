package unified.qol.search.match;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import unified.client.text.SearchFold;

/**
 * One prepared searchable field of a {@link SearchEntry}: the text as given, its lower-case form with diacritics
 * ({@link SearchFold#lowerCase}, for the unfolded preference) and its folded form ({@link SearchFold#fold}), plus the
 * folded words as code points for fuzzy matching. Words are split on spaces, hyphens, apostrophes and typographic
 * apostrophes (unified-search-v1.md §6.1). Prepared once when the snapshot is built, never per query. Immutable.
 */
public final class SearchField {
    private final FieldKind kind;
    private final String text;
    private final String unfolded;
    private final String folded;
    private final int[][] words;

    private SearchField(FieldKind kind, String text, String unfolded, String folded, int[][] words) {
        this.kind = kind;
        this.text = text;
        this.unfolded = unfolded;
        this.folded = folded;
        this.words = words;
    }

    /** The prepared field, or null when {@code text} folds to nothing. */
    static @Nullable SearchField of(FieldKind kind, @Nullable String text) {
        String folded = SearchFold.fold(text);
        if (text == null || folded.isEmpty()) {
            return null;
        }
        return new SearchField(kind, text, SearchFold.lowerCase(text), folded, words(folded));
    }

    public FieldKind kind() {
        return kind;
    }

    /** The text as the adapter supplied it. */
    public String text() {
        return text;
    }

    public String unfolded() {
        return unfolded;
    }

    public String folded() {
        return folded;
    }

    int wordCount() {
        return words.length;
    }

    /** Word {@code index} as code points; callers never modify it. */
    int[] word(int index) {
        return words[index];
    }

    boolean sameText(SearchField other) {
        return folded.equals(other.folded) && unfolded.equals(other.unfolded);
    }

    static boolean isWordSeparator(int cp) {
        return cp == ' ' || cp == '-' || cp == '\'' || cp == '’';
    }

    private static int[][] words(String folded) {
        List<int[]> out = new ArrayList<>();
        int start = 0;
        for (int i = 0; i <= folded.length(); i++) {
            if (i == folded.length() || isWordSeparator(folded.charAt(i))) {
                if (i > start) {
                    out.add(folded.substring(start, i).codePoints().toArray());
                }
                start = i + 1;
            }
        }
        return out.toArray(new int[0][]);
    }

    @Override
    public String toString() {
        return kind + ":" + text;
    }
}
