package unified.qol.search.match;

/**
 * Bounded optimal string alignment (OSA) distance (unified-search-v1.md §5.3, Q-USR4 [Approved 2026-12-10]).
 *
 * <p>OSA is the restricted Damerau-Levenshtein distance: insertion, deletion, substitution and the swap of two
 * adjacent characters each cost one, and no substring is edited twice (so "ca" to "abc" is 3, not 2 as in unrestricted
 * Damerau-Levenshtein). Characters are Unicode code points, not UTF-16 units: a supplementary character such as an
 * emoji is one character, never two edits. User-perceived characters (grapheme clusters: a letter with a kept mark, a
 * flag) are not treated as one unit; the folded text has few of them and V1 does not need it.
 *
 * <p>Bounded: only the diagonal band {@code |i - j| <= max} of the dynamic programme is computed (a cell outside it
 * is at least {@code |i - j|}), values are capped at {@code max + 1}, a length difference above {@code max} is
 * rejected at once, and the computation stops after row {@code i} when that row and the one before it hold nothing
 * below the bound: every later cell derives from these two rows (substitution, insertion, deletion from row
 * {@code i}, the adjacent swap from row {@code i - 1} plus one), so none can come back within it. Work is
 * O(min(n, m) · max) and memory three rows; nothing here is measured.
 */
public final class BoundedEditDistance {
    private BoundedEditDistance() {
    }

    /** The approved bound for a query term of {@code codePoints} characters: 0 up to 3, 1 up to 7, then 2. */
    public static int maxEdits(int codePoints) {
        return codePoints <= 3 ? 0 : codePoints <= 7 ? 1 : 2;
    }

    /** The OSA distance between {@code a} and {@code b} if it is at most {@code max}, otherwise {@code max + 1}. */
    public static int osa(int[] a, int[] b, int max) {
        if (max < 0) {
            throw new IllegalArgumentException("max must not be negative: " + max);
        }
        int n = a.length;
        int m = b.length;
        int cap = max + 1;
        if (Math.abs(n - m) > max) {
            return cap;
        }
        if (n == 0 || m == 0) {
            return Math.max(n, m); // within the bound: checked above
        }
        int[] twoBack = new int[m + 1];
        int[] previous = new int[m + 1];
        int[] current = new int[m + 1];
        for (int j = 0; j <= m; j++) {
            previous[j] = Math.min(j, cap);
        }
        int previousMin = 0;
        for (int i = 1; i <= n; i++) {
            int low = Math.max(1, i - max);
            int high = Math.min(m, i + max);
            current[0] = Math.min(i, cap);
            if (low > 1) {
                current[low - 1] = cap; // left of the band
            }
            int rowMin = current[0];
            int ai = a[i - 1];
            for (int j = low; j <= high; j++) {
                int bj = b[j - 1];
                int value = previous[j - 1] + (ai == bj ? 0 : 1);
                value = Math.min(value, previous[j] + 1);
                value = Math.min(value, current[j - 1] + 1);
                if (i > 1 && j > 1 && ai == b[j - 2] && a[i - 2] == bj) {
                    value = Math.min(value, twoBack[j - 2] + 1);
                }
                if (value > cap) {
                    value = cap;
                }
                current[j] = value;
                if (value < rowMin) {
                    rowMin = value;
                }
            }
            if (high < m) {
                current[high + 1] = cap; // right of the band, read by the next row
            }
            if (rowMin > max && previousMin >= max) {
                return cap;
            }
            int[] recycled = twoBack;
            twoBack = previous;
            previous = current;
            current = recycled;
            previousMin = rowMin;
        }
        return Math.min(previous[m], cap);
    }
}
