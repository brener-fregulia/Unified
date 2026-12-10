package unified.qol.search.match;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * The bounded OSA distance against independent oracles written here from the textbook definitions: a full-matrix OSA
 * and, to show where the two differ, unrestricted Damerau-Levenshtein. Correctness only; nothing is timed.
 */
class BoundedEditDistanceTest {
    /** Full-matrix optimal string alignment, no band, no cap, no early exit. */
    static int oracleOsa(int[] a, int[] b) {
        int[][] d = new int[a.length + 1][b.length + 1];
        for (int i = 0; i <= a.length; i++) {
            d[i][0] = i;
        }
        for (int j = 0; j <= b.length; j++) {
            d[0][j] = j;
        }
        for (int i = 1; i <= a.length; i++) {
            for (int j = 1; j <= b.length; j++) {
                int cost = a[i - 1] == b[j - 1] ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
                }
            }
        }
        return d[a.length][b.length];
    }

    /** Unrestricted Damerau-Levenshtein (Lowrance-Wagner), only to show the OSA restriction. */
    static int oracleDamerau(int[] a, int[] b) {
        int inf = a.length + b.length;
        int[][] d = new int[a.length + 2][b.length + 2];
        Map<Integer, Integer> lastRow = new HashMap<>();
        d[0][0] = inf;
        for (int i = 0; i <= a.length; i++) {
            d[i + 1][0] = inf;
            d[i + 1][1] = i;
        }
        for (int j = 0; j <= b.length; j++) {
            d[0][j + 1] = inf;
            d[1][j + 1] = j;
        }
        for (int i = 1; i <= a.length; i++) {
            int lastMatchColumn = 0;
            for (int j = 1; j <= b.length; j++) {
                int k = lastRow.getOrDefault(b[j - 1], 0);
                int l = lastMatchColumn;
                int cost = 1;
                if (a[i - 1] == b[j - 1]) {
                    cost = 0;
                    lastMatchColumn = j;
                }
                d[i + 1][j + 1] = Math.min(Math.min(d[i][j] + cost, d[i + 1][j] + 1),
                        Math.min(d[i][j + 1] + 1, d[k][l] + (i - k - 1) + 1 + (j - l - 1)));
            }
            lastRow.put(a[i - 1], i);
        }
        return d[a.length + 1][b.length + 1];
    }

    private static int[] cp(String text) {
        return text.codePoints().toArray();
    }

    private static int bounded(String a, String b, int max) {
        return BoundedEditDistance.osa(cp(a), cp(b), max);
    }

    @Test
    void approvedBounds() {
        assertEquals(0, BoundedEditDistance.maxEdits(0));
        assertEquals(0, BoundedEditDistance.maxEdits(3));
        assertEquals(1, BoundedEditDistance.maxEdits(4));
        assertEquals(1, BoundedEditDistance.maxEdits(7));
        assertEquals(2, BoundedEditDistance.maxEdits(8));
        assertEquals(2, BoundedEditDistance.maxEdits(40));
    }

    @Test
    void editKinds() {
        assertEquals(1, bounded("elyrta", "elytra", 1), "adjacent swap costs one");
        assertEquals(1, bounded("pedrneira", "pederneira", 2), "insertion");
        assertEquals(1, bounded("coppper", "copper", 1), "deletion");
        assertEquals(1, bounded("diamend", "diamond", 1), "substitution");
        assertEquals(2, bounded("eltyar", "elytra", 2), "two separate swaps");
        assertEquals(2, bounded("eltyr", "elytra", 2), "swap plus insertion");
        assertEquals(0, bounded("", "", 0));
        assertEquals(2, bounded("", "ab", 2));
        assertEquals(3, bounded("", "abc", 2), "beyond the bound: max + 1");
        assertEquals(2, bounded("abcd", "abcdef", 1), "length difference rejected at once");
        assertEquals(2, bounded("abcd", "wxyz", 1));
        assertThrows(IllegalArgumentException.class, () -> bounded("a", "b", -1));
    }

    @Test
    void osaIsNotUnrestrictedDamerau() {
        assertEquals(3, oracleOsa(cp("ca"), cp("abc")));
        assertEquals(2, oracleDamerau(cp("ca"), cp("abc")));
        assertEquals(3, bounded("ca", "abc", 3), "the bounded OSA follows OSA");
        assertEquals(3, bounded("ca", "abc", 2), "and rejects at bound 2, where Damerau would accept");
    }

    @Test
    void supplementaryCharactersAreOneCharacter() {
        assertEquals(1, bounded("a😀b", "ab", 1));
        assertEquals(1, bounded("a😀b", "a😃b", 1), "one substitution, not two UTF-16 units");
        assertEquals(1, bounded("😀😃", "😃😀", 1), "swap of two emoji");
        assertEquals(1, bounded("𝒜bc", "bc", 1));
    }

    @Test
    void exhaustiveSmallStringsMatchTheOracle() {
        List<int[]> strings = new ArrayList<>();
        int[] alphabet = {'a', 'b', 'c'};
        for (int length = 0; length <= 5; length++) {
            addAll(strings, new int[length], 0, alphabet);
        }
        int pairs = 0;
        for (int[] a : strings) {
            for (int[] b : strings) {
                int expected = oracleOsa(a, b);
                for (int max = 0; max <= 3; max++) {
                    assertEquals(Math.min(expected, max + 1), BoundedEditDistance.osa(a, b, max),
                            () -> new String(a, 0, a.length) + " / " + new String(b, 0, b.length));
                }
                pairs++;
            }
        }
        assertEquals(364 * 364, pairs);
    }

    @Test
    void seededRandomStringsMatchTheOracle() {
        Random random = new Random(20261210L);
        int[] alphabet = {'a', 'b', 'e', 'r', 0x00E9, 0x30C0, 0x1F600}; // Latin, é, ダ, an emoji
        for (int n = 0; n < 20_000; n++) {
            int[] a = randomString(random, alphabet, random.nextInt(12));
            int[] b = random.nextInt(3) == 0 ? mutate(random, a, alphabet) : randomString(random, alphabet,
                    random.nextInt(12));
            int expected = oracleOsa(a, b);
            int max = random.nextInt(4);
            assertEquals(Math.min(expected, max + 1), BoundedEditDistance.osa(a, b, max));
        }
    }

    @Test
    void repeatedCharactersAndBandEdges() {
        for (String[] pair : new String[][] {{"aaaa", "aaa"}, {"aaab", "abaa"}, {"abab", "baba"}, {"abba", "baab"},
                {"aabb", "bbaa"}, {"abcdefgh", "badcfehg"}, {"abcdefgh", "bacdefhg"}, {"xabcdefgh", "abcdefghx"}}) {
            int expected = oracleOsa(cp(pair[0]), cp(pair[1]));
            for (int max = 0; max <= 4; max++) {
                assertEquals(Math.min(expected, max + 1), bounded(pair[0], pair[1], max), pair[0] + "/" + pair[1]);
            }
        }
    }

    private static void addAll(List<int[]> out, int[] buffer, int position, int[] alphabet) {
        if (position == buffer.length) {
            out.add(buffer.clone());
            return;
        }
        for (int c : alphabet) {
            buffer[position] = c;
            addAll(out, buffer, position + 1, alphabet);
        }
    }

    private static int[] randomString(Random random, int[] alphabet, int length) {
        int[] out = new int[length];
        for (int i = 0; i < length; i++) {
            out[i] = alphabet[random.nextInt(alphabet.length)];
        }
        return out;
    }

    private static int[] mutate(Random random, int[] source, int[] alphabet) {
        List<Integer> out = new ArrayList<>();
        for (int c : source) {
            out.add(c);
        }
        for (int edits = random.nextInt(4); edits > 0; edits--) {
            int kind = random.nextInt(4);
            int at = out.isEmpty() ? 0 : random.nextInt(out.size());
            switch (kind) {
                case 0 -> out.add(at, alphabet[random.nextInt(alphabet.length)]);
                case 1 -> {
                    if (!out.isEmpty()) {
                        out.remove(at);
                    }
                }
                case 2 -> {
                    if (!out.isEmpty()) {
                        out.set(at, alphabet[random.nextInt(alphabet.length)]);
                    }
                }
                default -> {
                    if (at + 1 < out.size()) {
                        out.add(at, out.remove(at + 1));
                    }
                }
            }
        }
        return out.stream().mapToInt(Integer::intValue).toArray();
    }
}
