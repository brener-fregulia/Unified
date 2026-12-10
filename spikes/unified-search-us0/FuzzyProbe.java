import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * US0 experiment E2 (docs/discovery/unified-search-item-discovery.md §11): for realistic typing errors against the real
 * 26.3 item names (active language pt_br plus English), which bounded edit-distance policy finds the intended item
 * without flooding the list? Correctness only: counts and result lists, no timing.
 *
 * <p>Strong match = every query token is a substring of a folded name field (Search Core's AND-of-words rule). Fuzzy
 * match = every query token that has no strong match is within the policy's distance of some whole name token (and
 * tokens with a strong match still match). Identifiers are never matched fuzzily.
 */
public final class FuzzyProbe {
    record Item(String id, String en, String local, List<String> tokens, String foldedEn, String foldedLocal) {
    }

    record Policy(String name, boolean transpositions, int[] maxByLength, boolean prefix) {
        int max(int length) {
            return maxByLength[Math.min(length, maxByLength.length - 1)];
        }
    }

    // index = token length (capped at the last entry); value = max edits allowed
    static final int[] CONSERVATIVE = {0, 0, 0, 0, 1, 1, 1, 1, 2}; // <=3: 0, 4-7: 1, >=8: 2
    static final int[] LOOSE = {0, 0, 0, 1, 2};                     // 3: 1, >=4: 2
    static final List<Policy> POLICIES = List.of(
            new Policy("OSA-conservative", true, CONSERVATIVE, false),
            new Policy("Lev-conservative", false, CONSERVATIVE, false),
            new Policy("OSA-conservative+prefix", true, CONSERVATIVE, true),
            new Policy("OSA-loose", true, LOOSE, false));

    /** query, expected id (or "-" when no item should match), why. */
    static final String[][] QUERIES = {
            {"elytra", "minecraft:elytra", "English name, pt_br active"},
            {"elitro", "minecraft:elytra", "folded prefix of Élitros"},
            {"elyrta", "minecraft:elytra", "adjacent transposition"},
            {"elytr", "minecraft:elytra", "prefix while typing"},
            {"eltyra", "minecraft:elytra", "adjacent transposition"},
            {"pederniera", "minecraft:flint_and_steel", "adjacent transposition, pt_br"},
            {"pedrneira", "minecraft:flint_and_steel", "missing character"},
            {"diamnod", "minecraft:diamond", "adjacent transposition, English"},
            {"diamantte", "minecraft:diamond", "extra character, pt_br"},
            {"picareta diamnate", "minecraft:diamond_pickaxe", "two tokens, one typo"},
            {"swrod", "minecraft:diamond_sword", "transposition, English (any sword expected)"},
            {"cenora", "minecraft:carrot", "missing character, pt_br"},
            {"netherrite", "minecraft:netherite_ingot", "extra character"},
            {"shulkr", "minecraft:shulker_box", "missing character"},
            {"totme", "minecraft:totem_of_undying", "transposition, 5 letters"},
            {"bwo", "minecraft:bow", "3-letter transposition: must not be fuzzed"},
            {"ice", "minecraft:ice", "short exact"},
            {"cat", "-", "short, no fuzzy expected (only substring hits)"},
            {"xyzzy", "-", "nonsense: nothing"},
            {"maca", "minecraft:apple", "folded: Maçã and Maça both match strongly"},
            {"isqueiro", "-", "pt_pt name: no match without an alias (alias case is in the corpus)"},
            {"redstne", "minecraft:redstone", "missing character"},
            {"lantern", "minecraft:lantern", "exact English"},
            {"lanter", "minecraft:lantern", "prefix"},
            {"bamboo", "minecraft:bamboo", "exact; fuzzy must not add bamboo-like noise"},
            {"copper", "minecraft:copper_ingot", "exact token with many items"},
            {"coper", "minecraft:copper_ingot", "missing character, 5 letters: floods?"},
    };

    public static void main(String[] args) throws IOException {
        Path tsv = Path.of(args.length > 0 ? args[0] : "build/names.tsv");
        List<String> lines = Files.readAllLines(tsv, StandardCharsets.UTF_8);
        List<String> header = List.of(lines.getFirst().split("\t"));
        int en = header.indexOf("en_us");
        int local = header.indexOf(args.length > 1 ? args[1] : "pt_br");
        List<Item> items = new ArrayList<>();
        for (String line : lines.subList(1, lines.size())) {
            String[] c = line.split("\t");
            String fe = FoldProbe.proposedFold(c[en]);
            String fl = FoldProbe.proposedFold(c[local]);
            Set<String> tokens = new LinkedHashSet<>();
            for (String t : (fe + " " + fl).split("[ \\-'’]+")) {
                if (!t.isEmpty()) {
                    tokens.add(t);
                }
            }
            items.add(new Item(c[0], c[en], c[local], List.copyOf(tokens), fe, fl));
        }
        System.out.printf("items %d, active language %s, fuzzy compares whole name tokens%n%n", items.size(),
                header.get(local));
        for (String[] q : QUERIES) {
            String query = FoldProbe.proposedFold(q[0]);
            String[] terms = query.split(" ");
            List<Item> strong = items.stream().filter(it -> allStrong(it, terms)).toList();
            System.out.printf("query %-18s expect %-26s (%s)%n", q[0], q[1], q[2]);
            System.out.printf("  strong: %3d %s%s%n", strong.size(), found(strong, q[1]), sample(strong));
            for (Policy p : POLICIES) {
                List<Scored> fuzzy = new ArrayList<>();
                for (Item it : items) {
                    if (strong.contains(it)) {
                        continue;
                    }
                    int cost = fuzzyCost(it, terms, p);
                    if (cost >= 0) {
                        fuzzy.add(new Scored(it, cost));
                    }
                }
                fuzzy.sort(Comparator.comparingInt(Scored::cost).thenComparing(s -> s.item().id()));
                List<Item> f = fuzzy.stream().map(Scored::item).toList();
                System.out.printf("  %-24s fuzzy-only: %3d %s%s%n", p.name(), f.size(), found(f, q[1]), sample(f));
            }
        }
    }

    record Scored(Item item, int cost) {
    }

    static boolean allStrong(Item it, String[] terms) {
        for (String t : terms) {
            if (!it.foldedEn().contains(t) && !it.foldedLocal().contains(t)) {
                return false;
            }
        }
        return true;
    }

    /** Sum of edits over fuzzy-matched terms; -1 when some term matches neither strongly nor fuzzily. */
    static int fuzzyCost(Item it, String[] terms, Policy p) {
        int total = 0;
        for (String term : terms) {
            if (it.foldedEn().contains(term) || it.foldedLocal().contains(term)) {
                continue;
            }
            int max = p.max(term.codePointCount(0, term.length()));
            if (max == 0) {
                return -1;
            }
            int best = Integer.MAX_VALUE;
            for (String token : it.tokens()) {
                best = Math.min(best, distance(term, token, max, p.transpositions()));
                if (p.prefix() && token.length() > term.length()) {
                    best = Math.min(best, distance(term, token.substring(0, term.length()), max, p.transpositions()));
                }
            }
            if (best > max) {
                return -1;
            }
            total += best;
        }
        return total;
    }

    /**
     * Bounded Levenshtein or optimal string alignment (adjacent transpositions cost 1) over UTF-16 units (the probe's
     * strings are BMP). Returns max + 1 as soon as the bound is exceeded (length difference or a whole row above max).
     */
    static int distance(String a, String b, int max, boolean transpositions) {
        if (Math.abs(a.length() - b.length()) > max) {
            return max + 1;
        }
        int[] prev2 = new int[b.length() + 1];
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            int rowMin = cur[0];
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                int v = Math.min(Math.min(prev[j] + 1, cur[j - 1] + 1), prev[j - 1] + cost);
                if (transpositions && i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2)
                        && a.charAt(i - 2) == b.charAt(j - 1)) {
                    v = Math.min(v, prev2[j - 2] + 1);
                }
                cur[j] = v;
                rowMin = Math.min(rowMin, v);
            }
            if (rowMin > max) {
                return max + 1;
            }
            int[] t = prev2;
            prev2 = prev;
            prev = cur;
            cur = t;
        }
        return Math.min(prev[b.length()], max + 1);
    }

    static String found(List<Item> list, String expected) {
        if (expected.equals("-")) {
            return "";
        }
        boolean any = expected.equals("minecraft:diamond_sword")
                ? list.stream().anyMatch(i -> i.id().endsWith("_sword"))
                : list.stream().anyMatch(i -> i.id().equals(expected));
        return any ? "[expected found] " : "[expected NOT found] ";
    }

    static String sample(List<Item> list) {
        return list.stream().limit(6).map(i -> i.id().substring(10) + "(" + i.local() + ")").toList().toString();
    }
}
