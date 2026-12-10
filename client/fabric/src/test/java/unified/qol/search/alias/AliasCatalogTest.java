package unified.qol.search.alias;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Alias file format, validation policy and catalog (unified-search-v1.md §8). */
class AliasCatalogTest {
    private static AliasParser.Result parse(String json) {
        return AliasParser.parse("test.json", new StringReader(json));
    }

    private static String file(String aliases) {
        return "{\"schemaVersion\": 1, \"aliases\": {" + aliases + "}}";
    }

    @Test
    void shippedCatalogIsValidAndApproved() {
        InputStream in = AliasCatalogTest.class.getResourceAsStream("/assets/qol_unified/search/aliases/pt_br.json");
        AliasParser.Result result = AliasParser.parse("pt_br.json", new InputStreamReader(in, StandardCharsets.UTF_8));
        assertEquals(List.of(), result.problems());
        // Q-USR3: only the verified historical alias of US0 E3; anything else needs PO approval and a test change.
        assertEquals(1, result.entries().size());
        AliasEntry isqueiro = result.entries().getFirst();
        assertEquals("minecraft:flint_and_steel", isqueiro.itemId());
        assertEquals("Isqueiro", isqueiro.alias());
        assertEquals(AliasCategory.HISTORICAL, isqueiro.category());
        assertTrue(isqueiro.source().contains("1.8.9") && isqueiro.source().contains("item.flintAndSteel.name"));
        // Game-data checks against the verified 26.3 fixture: current pt_br name and vanilla id.
        assertEquals(List.of(), AliasParser.check("pt_br.json", result.entries(),
                Map.of("minecraft:flint_and_steel", "Pederneira"), Set.of("minecraft:flint_and_steel")));
        assertTrue(AliasCatalogTest.class.getResource("/assets/qol_unified/search/aliases/neutral.json") == null,
                "no neutral aliases are approved");
    }

    @Test
    void gameDataChecks() {
        List<AliasEntry> entries = List.of(new AliasEntry("minecraft:flint_and_steel", "Pederneira",
                AliasCategory.COMMUNITY, null), new AliasEntry("minecraft:not_an_item", "x", AliasCategory.COMMUNITY,
                null), new AliasEntry("othermod:gadget", "y", AliasCategory.COMMUNITY, null));
        List<AliasProblem> problems = AliasParser.check("pt_br.json", entries,
                Map.of("minecraft:flint_and_steel", "Pederneira"), Set.of("minecraft:flint_and_steel"));
        assertEquals(2, problems.size(), problems.toString());
        assertTrue(problems.get(0).message().contains("current name"));
        assertTrue(problems.get(1).message().contains("unknown vanilla item"));
    }

    @Test
    void validFileWithSeveralEntries() {
        AliasParser.Result result = parse(file("""
                "minecraft:flint_and_steel": [
                  {"alias": "isqueiro", "category": "historical", "source": "1.8.9"},
                  {"alias": "acendedor", "category": "community"}],
                "othermod:gadget": [{"alias": "treco", "category": "regional"}],
                "minecraft:torch": [{"alias": "isqueiro", "category": "community"}]"""));
        assertEquals(List.of(), result.problems());
        assertEquals(4, result.entries().size(), "one alias may serve several items; modded ids are valid");
    }

    @Test
    void fileLevelRejections() {
        for (String bad : new String[] {"", "[]", "{", "{\"schemaVersion\": 1, \"aliases\": {}} {}",
                "{\"schemaVersion\": 2, \"aliases\": {}}", "{\"schemaVersion\": 1.0, \"aliases\": {}}",
                "{\"schemaVersion\": \"1\", \"aliases\": {}}", "{\"aliases\": {}}", "{\"schemaVersion\": 1}",
                "{\"schemaVersion\": 1, \"aliases\": []}", "{\"schemaVersion\": 1, \"aliases\": {}, \"extra\": 0}",
                "{\"schemaVersion\": 1, \"aliases\": {\"minecraft:a\": [], \"minecraft:a\": []}}",
                "{'schemaVersion': 1, 'aliases': {}}", "{\"schemaVersion\": 1, \"aliases\": {},}"}) {
            AliasParser.Result result = parse(bad);
            assertTrue(result.entries().isEmpty(), bad);
            assertTrue(!result.problems().isEmpty() && result.problems().getFirst().message().contains("file"), bad);
        }
    }

    @Test
    void entryLevelRejectionsKeepTheRest() {
        String[] badEntries = {
            "\"alias\": \"\", \"category\": \"community\"",
            "\"alias\": \"  \", \"category\": \"community\"",
            "\"alias\": \" x\", \"category\": \"community\"",
            "\"alias\": \"a\\u0007b\", \"category\": \"community\"",
            "\"alias\": \"mod:x\", \"category\": \"community\"",
            "\"alias\": \"#logs\", \"category\": \"community\"",
            "\"alias\": 3, \"category\": \"community\"",
            "\"category\": \"community\"",
            "\"alias\": \"x\"",
            "\"alias\": \"x\", \"category\": \"slang\"",
            "\"alias\": \"x\", \"category\": \"Historical\", \"source\": \"s\"",
            "\"alias\": \"x\", \"category\": \"historical\"",
            "\"alias\": \"x\", \"category\": \"historical\", \"source\": \" \"",
            "\"alias\": \"x\", \"category\": \"community\", \"source\": 1",
            "\"alias\": \"x\", \"category\": \"community\", \"note\": \"n\"",
        };
        for (String bad : badEntries) {
            AliasParser.Result result = parse(file("\"minecraft:stick\": [{" + bad + "}, "
                    + "{\"alias\": \"graveto velho\", \"category\": \"community\"}]"));
            assertEquals(1, result.entries().size(), bad);
            assertEquals(1, result.problems().size(), bad);
            assertTrue(result.problems().getFirst().location().endsWith("minecraft:stick[0]"), bad);
        }
        AliasParser.Result notObject = parse(file("\"minecraft:stick\": [\"x\"]"));
        assertEquals(1, notObject.problems().size());
    }

    @Test
    void itemLevelRejectionsAndDuplicates() {
        AliasParser.Result result = parse(file("""
                "Minecraft:Stick": [{"alias": "a", "category": "community"}],
                "stick": [{"alias": "b", "category": "community"}],
                "minecraft:stick": {"alias": "c", "category": "community"},
                "minecraft:torch": [{"alias": "Tocha Velha", "category": "community"},
                                    {"alias": "tocha  velha", "category": "community"},
                                    {"alias": "TÓCHA VELHA", "category": "community"},
                                    {"alias": "lanterna", "category": "community"}]"""));
        assertEquals(List.of("Tocha Velha", "lanterna"), result.entries().stream().map(AliasEntry::alias).toList());
        assertEquals(5, result.problems().size(), result.problems().toString());
    }

    @Test
    void catalogLookups() {
        Map<String, List<AliasEntry>> files = new HashMap<>();
        List<AliasEntry> ptBr = new ArrayList<>(List.of(
                new AliasEntry("minecraft:flint_and_steel", "Isqueiro", AliasCategory.HISTORICAL, "1.8.9"),
                new AliasEntry("minecraft:flint_and_steel", "acendedor", AliasCategory.COMMUNITY, null)));
        files.put("PT_BR", ptBr);
        files.put(AliasCatalog.NEUTRAL, List.of(
                new AliasEntry("minecraft:flint_and_steel", "isqueiro", AliasCategory.ABBREVIATION, null),
                new AliasEntry("minecraft:flint_and_steel", "f&s", AliasCategory.ABBREVIATION, null)));
        AliasCatalog catalog = AliasCatalog.of(files);
        ptBr.clear();
        files.clear();
        assertEquals(List.of("Isqueiro", "acendedor", "f&s"), catalog.aliasesFor("minecraft:flint_and_steel", "pt_br"),
                "language first, then neutral, folded repeats once; input changes do not leak in");
        assertEquals(List.of("isqueiro", "f&s"), catalog.aliasesFor("minecraft:flint_and_steel", "en_us"),
                "a language without a file still gets neutral aliases");
        assertEquals(List.of(), catalog.aliasesFor("minecraft:stick", "pt_br"));
        assertEquals(List.of(), AliasCatalog.EMPTY.aliasesFor("minecraft:stick", "pt_br"));
        assertEquals(2, catalog.entries("pt_br").size());
        assertThrows(UnsupportedOperationException.class,
                () -> catalog.aliasesFor("minecraft:flint_and_steel", "pt_br").add("x"));
        assertThrows(UnsupportedOperationException.class, () -> catalog.entries("pt_br").clear());
        assertEquals(catalog.aliasesFor("minecraft:flint_and_steel", "pt_br"),
                catalog.aliasesFor("minecraft:flint_and_steel", "pt_br"), "deterministic");
    }
}
