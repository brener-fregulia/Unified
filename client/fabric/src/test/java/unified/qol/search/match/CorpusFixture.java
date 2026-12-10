package unified.qol.search.match;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import unified.qol.search.alias.AliasCatalog;
import unified.qol.search.alias.AliasParser;

/**
 * The corpus fixture (test resources unified-search/corpus/): verified 26.3 item names per language and the shipped
 * alias catalog, turned into snapshots the way the US2 adapter will (local name, English name unless English is
 * active, aliases for the language). Host order is the order of names.tsv.
 */
final class CorpusFixture {
    static final String ALIAS_RESOURCE = "/assets/qol_unified/search/aliases/pt_br.json";

    private CorpusFixture() {
    }

    /** id -> language -> name (empty names left out). */
    static Map<String, Map<String, String>> names() {
        List<String[]> rows = rows("/unified-search/corpus/names.tsv");
        String[] header = rows.getFirst();
        Map<String, Map<String, String>> out = new LinkedHashMap<>();
        for (String[] row : rows.subList(1, rows.size())) {
            Map<String, String> byLanguage = new LinkedHashMap<>();
            for (int i = 1; i < header.length; i++) {
                if (i < row.length && !row[i].isEmpty()) {
                    byLanguage.put(header[i], row[i]);
                }
            }
            out.put(row[0], byLanguage);
        }
        return out;
    }

    static AliasCatalog shippedAliases() {
        AliasParser.Result result = AliasParser.parse("pt_br.json", reader(ALIAS_RESOURCE));
        if (!result.problems().isEmpty()) {
            throw new AssertionError("shipped alias file has problems: " + result.problems());
        }
        return AliasCatalog.of(Map.of("pt_br", result.entries()));
    }

    static SearchSnapshot<String> snapshot(String language, AliasCatalog aliases, SearchGeneration generation) {
        List<SearchEntry<String>> entries = new ArrayList<>();
        names().forEach((id, byLanguage) -> {
            String local = byLanguage.get(language);
            String english = language.equals("en_us") ? null : byLanguage.get("en_us");
            entries.add(SearchEntry.of(id, id, local == null ? List.of() : List.of(local), english,
                    aliases.aliasesFor(id, language)));
        });
        return SearchSnapshot.of(entries, generation);
    }

    static List<String[]> rows(String resource) {
        List<String[]> rows = new ArrayList<>();
        try (BufferedReader reader = reader(resource)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.isEmpty() && !line.startsWith("#")) {
                    rows.add(line.split("\t", -1));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return rows;
    }

    static BufferedReader reader(String resource) {
        InputStream in = CorpusFixture.class.getResourceAsStream(resource);
        if (in == null) {
            throw new AssertionError("missing resource " + resource);
        }
        return new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
    }

    static List<String> ids(String column) {
        if (column.equals("-")) {
            return List.of();
        }
        return Arrays.stream(column.split(" ")).map(id -> id.contains(":") ? id : "minecraft:" + id).toList();
    }
}
