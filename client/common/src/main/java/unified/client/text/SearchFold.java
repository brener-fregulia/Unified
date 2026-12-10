package unified.client.text;

import java.text.Normalizer;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * The one text normalization behind every Unified Client search: QoL's Search Core ({@code SearchText}),
 * Unified Settings ({@code WorkspaceNavigation.normalize}) and Unified Search
 * (docs/qol/specifications/unified-search-v1.md §6.1, BL-US2, Q-USR8 [Approved 2026-12-10]).
 *
 * <p>{@link #fold}: Unicode NFD; combining diacritics removed, and only those of the five combining-diacritic blocks
 * (U+0300–036F, U+1AB0–1AFF, U+1DC0–1DFF, U+20D0–20FF, U+FE20–FE2F) plus the optional Arabic marks (U+064B–0655:
 * tanwin, short vowels, shadda, sukun, maddah and hamza above or below; U+0670 superscript alef; Q-USR12, US2);
 * whitespace (Unicode whitespace and space separators, so the no-break space too) collapsed to one space and trimmed;
 * NFC; lower case with {@code Locale.ROOT}; finally every precomposed Hangul syllable written as its conjoining jamo.
 * So "Élitros" is "elitros", "Лёд" is "лед", "İksir" is "iksir", while Japanese voicing marks ("ダ" stays distinct from
 * "タ"), Indic vowel signs and Thai vowels, which are not in those blocks, are kept and recomposed.
 *
 * <p>The Arabic marks are optional in everyday typing, like Latin accents: "اخضر" finds "أخضر" (the hamza of "أ" is
 * U+0654 after NFD), "مسمد" finds "مسمِّد". The rest of the Arabic combining range (U+0656–065F: signs of other
 * languages written in Arabic script, some of them part of a letter) is kept; no Minecraft 26.3 language uses it.
 *
 * <p>The Hangul step keeps the behavior every search had before (it decomposed all text): a syllable still being
 * composed by an input method ("모" on the way to "몬") is a prefix of the finished one. Hangul decomposition is
 * canonical and adds no mark, so it changes nothing else.
 *
 * <p>Deliberate limits (product policy, not linguistic truth): no compatibility normalization (NFKC: "²" stays "²"),
 * no transliteration, stemming or locale-specific case rules; "ł", "ß", dotless "ı", "ø" and Greek final "ς" are
 * distinct letters, not accented ones; accent folding may make different words equal ("Maçã" and "Maça", "پر" and
 * "پُر"); a standalone hamza letter ("ء", U+0621), alef wasla and tatweel are kept. Displayed text is never changed:
 * this is only the search form.
 *
 * <p>Pure and thread-safe. It allocates, so callers fold their data once when it changes, never per frame.
 */
public final class SearchFold {
    private SearchFold() {
    }

    /** The search form of {@code text}, whitespace collapsed and trimmed; empty for null or empty text. */
    public static String fold(@Nullable String text) {
        return normalize(text, true, true);
    }

    /**
     * As {@link #fold} without touching whitespace: Unified Settings matches a trimmed query as one phrase and has
     * never collapsed inner spaces.
     */
    public static String foldKeepingSpaces(@Nullable String text) {
        return normalize(text, true, false);
    }

    /**
     * The same form without removing diacritics (whitespace collapsed, NFC, lower case, Hangul as jamo): used to
     * prefer a match that needed no accent folding ("maçã" finds "Maçã" before "Maça").
     */
    public static String lowerCase(@Nullable String text) {
        return normalize(text, false, true);
    }

    /** Whether {@code codePoint} is a combining mark that {@link #fold} removes. */
    public static boolean isRemovedDiacritic(int codePoint) {
        return codePoint >= 0x0300 && codePoint <= 0x036F
                || codePoint >= 0x1AB0 && codePoint <= 0x1AFF
                || codePoint >= 0x1DC0 && codePoint <= 0x1DFF
                || codePoint >= 0x20D0 && codePoint <= 0x20FF
                || codePoint >= 0xFE20 && codePoint <= 0xFE2F
                || codePoint >= 0x064B && codePoint <= 0x0655
                || codePoint == 0x0670;
    }

    private static String normalize(@Nullable String text, boolean removeDiacritics, boolean collapseSpaces) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        boolean ascii = isAscii(text);
        String decomposed = ascii ? text : Normalizer.normalize(text, Normalizer.Form.NFD);
        StringBuilder out = new StringBuilder(decomposed.length());
        boolean pendingSpace = false;
        int i = 0;
        while (i < decomposed.length()) {
            int cp = decomposed.codePointAt(i);
            i += Character.charCount(cp);
            if (removeDiacritics && isRemovedDiacritic(cp)) {
                continue;
            }
            if (collapseSpaces && isSpace(cp)) {
                if (!out.isEmpty()) {
                    pendingSpace = true;
                }
                continue;
            }
            if (pendingSpace) {
                out.append(' ');
                pendingSpace = false;
            }
            out.appendCodePoint(cp);
        }
        if (ascii) {
            return out.toString().toLowerCase(Locale.ROOT);
        }
        String composed = Normalizer.normalize(out, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        return decomposeHangul(composed);
    }

    private static boolean isAscii(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) >= 0x80) {
                return false;
            }
        }
        return true;
    }

    private static boolean isSpace(int cp) {
        return Character.isWhitespace(cp) || Character.isSpaceChar(cp);
    }

    // Hangul syllable decomposition, Unicode Standard §3.12 (the canonical decomposition NFD applies).
    private static final int S_BASE = 0xAC00;
    private static final int L_BASE = 0x1100;
    private static final int V_BASE = 0x1161;
    private static final int T_BASE = 0x11A7;
    private static final int V_COUNT = 21;
    private static final int T_COUNT = 28;
    private static final int N_COUNT = V_COUNT * T_COUNT;
    private static final int S_COUNT = 19 * N_COUNT;

    private static String decomposeHangul(String text) {
        int first = -1;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= S_BASE && c < S_BASE + S_COUNT) {
                first = i;
                break;
            }
        }
        if (first < 0) {
            return text;
        }
        StringBuilder out = new StringBuilder(text.length() + 8);
        out.append(text, 0, first);
        for (int i = first; i < text.length(); i++) {
            char c = text.charAt(i); // Hangul syllables are in the BMP; surrogates pass through unchanged
            int s = c - S_BASE;
            if (s < 0 || s >= S_COUNT) {
                out.append(c);
                continue;
            }
            out.append((char) (L_BASE + s / N_COUNT));
            out.append((char) (V_BASE + (s % N_COUNT) / T_COUNT));
            int t = s % T_COUNT;
            if (t != 0) {
                out.append((char) (T_BASE + t));
            }
        }
        return out.toString();
    }
}
