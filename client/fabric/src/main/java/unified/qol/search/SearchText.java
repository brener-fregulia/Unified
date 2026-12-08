package unified.qol.search;

import java.text.Normalizer;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * The text normalization every Unified: QoL search shares (docs/discovery/unified-search-architecture.md §6.1).
 *
 * <p>{@link #fold} turns text into its search form: Unicode NFD, combining marks removed (so "Música" becomes "musica"
 * and a pre-composed "é" equals "e" + U+0301), runs of whitespace collapsed to one space and trimmed, then lower case
 * with {@code Locale.ROOT}. It is the same rule the Unified Settings workspace and Keyboard Map used, plus whitespace
 * collapsing. Compatibility forms (NFKD: ligatures, full-width letters, superscripts) are deliberately not folded, so
 * "²" stays distinct from "2". The text comes from the consumer in the active game language; nothing is translated
 * here.
 *
 * <p>Pure and thread-safe; it allocates, so callers fold once when their data changes, never per frame.
 */
public final class SearchText {
    private SearchText() {
    }

    /** The search form of {@code text}; empty for null or empty text. */
    public static String fold(@Nullable String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        String decomposed = isAscii(text) ? text : Normalizer.normalize(text, Normalizer.Form.NFD);
        StringBuilder out = new StringBuilder(decomposed.length());
        boolean pendingSpace = false;
        int i = 0;
        while (i < decomposed.length()) {
            int cp = decomposed.codePointAt(i);
            i += Character.charCount(cp);
            if (isMark(cp)) {
                continue;
            }
            if (Character.isWhitespace(cp) || Character.isSpaceChar(cp)) {
                if (!out.isEmpty()) {
                    pendingSpace = true;
                }
            } else {
                if (pendingSpace) {
                    out.append(' ');
                    pendingSpace = false;
                }
                out.appendCodePoint(cp);
            }
        }
        return out.toString().toLowerCase(Locale.ROOT);
    }

    private static boolean isAscii(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) >= 0x80) {
                return false;
            }
        }
        return true;
    }

    /** {@code \p{M}}: the combining marks NFD splits off letters. */
    private static boolean isMark(int cp) {
        int type = Character.getType(cp);
        return type == Character.NON_SPACING_MARK || type == Character.ENCLOSING_MARK
                || type == Character.COMBINING_SPACING_MARK;
    }
}
