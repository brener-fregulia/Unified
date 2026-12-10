import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * US0 experiment E1 (docs/discovery/unified-search-item-discovery.md §9): what does Search Core's fold do to real item
 * names in several scripts, and would a narrower rule keep meaningful distinctions?
 *
 * <p>Compares the production {@code unified.qol.search.SearchText.fold} (compiled unchanged from client/fabric, see the
 * README) with {@link #proposedFold}: the same steps, but only marks from the combining-diacritics blocks are removed
 * and the result is recomposed (NFC), so kana voicing marks, Indic and Thai vowel signs and Hangul stay intact.
 * Correctness only: no timing is taken or printed.
 */
public final class FoldProbe {
    public static void main(String[] args) throws IOException {
        List<String> samples = List.of("Élitros", "elitro", "Maçã", "Maça", "Lã Branca", "Bússola", "Έλυτρα", "Лёд",
                "Огниво", "Чайник", "İksir", "Çakmak Taşı ve Çelik", "ダイヤモンド", "タイヤ", "バケツ", "エリトラ",
                "鞘翅", "钻石剑", "다이아몬드", "पक्षवर्म", "हीरा", "หินเหล็กไฟกับเหล็กกล้า", "Ελυτρα", "minecraft:elytra",
                "#minecraft:logs", "Eichenholzbretter", "Weiße Wolle", "ﬁ ligature", "Full-width ＡＢＣ",
                "  Balde de   Água ");
        System.out.println("== E1a: sample strings (production fold | proposed fold)");
        for (String s : samples) {
            System.out.printf("%-28s | %-28s | %s%n", s, unified.qol.search.SearchText.fold(s), proposedFold(s));
        }
        Path tsv = Path.of(args.length > 0 ? args[0] : "build/names.tsv");
        List<String> lines = Files.readAllLines(tsv, StandardCharsets.UTF_8);
        String[] header = lines.getFirst().split("\t");
        System.out.println();
        System.out.println("== E1b: distinct item names that become equal after folding, per language");
        System.out.println("language  names  collisions(production)  collisions(proposed)  examples(production)");
        for (int col = 1; col < header.length; col++) {
            Map<String, TreeSet<String>> prod = new TreeMap<>();
            Map<String, TreeSet<String>> prop = new TreeMap<>();
            TreeSet<String> names = new TreeSet<>();
            for (String line : lines.subList(1, lines.size())) {
                String name = line.split("\t")[col];
                names.add(name);
                prod.computeIfAbsent(unified.qol.search.SearchText.fold(name), k -> new TreeSet<>()).add(name);
                prop.computeIfAbsent(proposedFold(name), k -> new TreeSet<>()).add(name);
            }
            List<String> examples = new ArrayList<>();
            int prodCollisions = 0;
            for (TreeSet<String> group : prod.values()) {
                if (group.size() > 1) {
                    prodCollisions++;
                    if (examples.size() < 3) {
                        examples.add(String.join(" = ", group));
                    }
                }
            }
            long propCollisions = prop.values().stream().filter(g -> g.size() > 1).count();
            System.out.printf("%-8s  %5d  %21d  %20d  %s%n", header[col], names.size(), prodCollisions, propCollisions,
                    examples);
        }
        System.out.println();
        System.out.println("== E1c: substring false positives for ja_jp query タイヤ (tire) against item names");
        int jaCol = List.of(header).indexOf("ja_jp");
        Map<String, Integer> hits = new LinkedHashMap<>();
        for (String line : lines.subList(1, lines.size())) {
            String name = line.split("\t")[jaCol];
            if (unified.qol.search.SearchText.fold(name).contains(unified.qol.search.SearchText.fold("タイヤ"))) {
                hits.merge("production", 1, Integer::sum);
            }
            if (proposedFold(name).contains(proposedFold("タイヤ"))) {
                hits.merge("proposed", 1, Integer::sum);
            }
        }
        System.out.println(hits.isEmpty() ? "{}" : hits);
    }

    /** Candidate rule for US1: strip only combining diacritics, recompose, collapse whitespace, lower-case (ROOT). */
    static String proposedFold(String text) {
        String decomposed = Normalizer.normalize(text, Normalizer.Form.NFD);
        StringBuilder out = new StringBuilder(decomposed.length());
        boolean pendingSpace = false;
        for (int i = 0; i < decomposed.length(); ) {
            int cp = decomposed.codePointAt(i);
            i += Character.charCount(cp);
            if (isCombiningDiacritic(cp)) {
                continue;
            }
            if (Character.isWhitespace(cp) || Character.isSpaceChar(cp)) {
                pendingSpace = !out.isEmpty();
                continue;
            }
            if (pendingSpace) {
                out.append(' ');
                pendingSpace = false;
            }
            out.appendCodePoint(cp);
        }
        return Normalizer.normalize(out, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    }

    private static boolean isCombiningDiacritic(int cp) {
        return (cp >= 0x0300 && cp <= 0x036F) || (cp >= 0x1AB0 && cp <= 0x1AFF) || (cp >= 0x1DC0 && cp <= 0x1DFF)
                || (cp >= 0x20D0 && cp <= 0x20FF) || (cp >= 0xFE20 && cp <= 0xFE2F);
    }
}
