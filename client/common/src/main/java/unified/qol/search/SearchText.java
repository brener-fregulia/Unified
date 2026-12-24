package unified.qol.search;

import org.jspecify.annotations.Nullable;
import unified.client.text.SearchFold;

/**
 * The text normalization every Unified: QoL search shares (docs/discovery/unified-search-architecture.md §6.1).
 *
 * <p>{@link #fold} turns text into its search form; since US1 (2026-12-10) it is {@link SearchFold#fold}, the one
 * implementation Unified Settings also uses: NFD, only combining diacritics removed (so "Música" becomes "musica" and
 * a pre-composed "é" equals "e" + U+0301, while Japanese voicing marks and Indic or Thai vowel signs are kept), runs
 * of whitespace collapsed to one space and trimmed, NFC, then lower case with {@code Locale.ROOT}. Compatibility forms
 * (NFKD: ligatures, full-width letters, superscripts) are deliberately not folded, so "²" stays distinct from "2". The
 * text comes from the consumer in the active game language; nothing is translated here.
 *
 * <p>Pure and thread-safe; it allocates, so callers fold once when their data changes, never per frame.
 */
public final class SearchText {
    private SearchText() {
    }

    /** The search form of {@code text}; empty for null or empty text. */
    public static String fold(@Nullable String text) {
        return SearchFold.fold(text);
    }
}
