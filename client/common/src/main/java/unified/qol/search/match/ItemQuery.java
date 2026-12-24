package unified.qol.search.match;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import unified.client.text.SearchFold;

/**
 * A plain-text query prepared for Unified Search matching (unified-search-v1.md §5, §6.1), made once each time the
 * text changes.
 *
 * <p>The adapter passes only text it has classified as ordinary: a query the host handles with its own syntax (a
 * {@code #} tag, a {@code namespace:path} identifier, anything in JEI) never reaches here (§4.4). The raw text is
 * split on Unicode whitespace into terms; each term keeps its lower-case form with diacritics and its folded form.
 * Terms that fold to nothing are dropped, and so is a repeated term (the AND of a term with itself adds nothing).
 * Each term carries its fuzzy edit bound from its folded length in code points. Immutable.
 */
public final class ItemQuery {
    public static final ItemQuery EMPTY = new ItemQuery("", List.of());

    private final String original;
    private final List<Term> terms;

    private ItemQuery(String original, List<Term> terms) {
        this.original = original;
        this.terms = terms;
    }

    /** One term: its lower-case form, folded form and fuzzy bound. */
    public record Term(String unfolded, String folded, int maxEdits) {
        int[] codePoints() {
            return folded.codePoints().toArray();
        }
    }

    public static ItemQuery of(@Nullable String raw) {
        if (raw == null || raw.isEmpty()) {
            return EMPTY;
        }
        List<Term> terms = new ArrayList<>();
        int start = -1;
        for (int i = 0; i <= raw.length(); ) {
            int cp = i < raw.length() ? raw.codePointAt(i) : ' ';
            boolean space = i == raw.length() || Character.isWhitespace(cp) || Character.isSpaceChar(cp);
            if (space && start >= 0) {
                addTerm(terms, raw.substring(start, i));
                start = -1;
            } else if (!space && start < 0) {
                start = i;
            }
            i += i < raw.length() ? Character.charCount(cp) : 1;
        }
        return terms.isEmpty() ? EMPTY : new ItemQuery(raw, List.copyOf(terms));
    }

    private static void addTerm(List<Term> terms, String token) {
        String folded = SearchFold.fold(token);
        if (folded.isEmpty()) {
            return; // a lone combining diacritic
        }
        for (Term term : terms) {
            if (term.folded.equals(folded)) {
                return;
            }
        }
        int length = folded.codePointCount(0, folded.length());
        terms.add(new Term(SearchFold.lowerCase(token), folded, BoundedEditDistance.maxEdits(length)));
    }

    /** The text as typed. */
    public String original() {
        return original;
    }

    public List<Term> terms() {
        return terms;
    }

    public boolean isEmpty() {
        return terms.isEmpty();
    }

    @Override
    public String toString() {
        return "ItemQuery" + terms;
    }
}
