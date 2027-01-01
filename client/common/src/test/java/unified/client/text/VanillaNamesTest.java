package unified.client.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * A Portuguese text of Unified that names a block calls it what Minecraft calls it (BL-TR1). Where the English text has
 * the block, the Portuguese one must have Minecraft's name for it, in the singular or the plural. The Portuguese names
 * are those of Minecraft's own {@code pt_br.json}, the same in 1.21.11, 26.2, 26.3 and 26.4 (checked 2027-01-01); that
 * file is a downloaded asset, so a unit test cannot read it.
 */
class VanillaNamesTest {
    private static final List<String> NAMESPACES =
            List.of("qol_unified", "unified_client", "unified_optimizations", "unified_settings");

    /** One vanilla block: its translation key, its English name as our texts use it and its Portuguese name. */
    private record Name(String key, Pattern english, Pattern portuguese) {
        static Name of(String key, String english, String portuguese) {
            int flags = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
            return new Name(key, Pattern.compile(english, flags), Pattern.compile(portuguese, flags));
        }
    }

    private static final List<Name> NAMES = List.of(
            Name.of("block.minecraft.ender_chest", "\\bender chests?\\b", "\\bbaús? de ender\\b"), // Baú de Ender
            Name.of("block.minecraft.trial_spawner", "\\btrial spawners?\\b",
                    "\\bgerador(es)? do desafio\\b"), // Gerador do Desafio
            Name.of("block.minecraft.shulker_box", "\\bshulker box(es)?\\b(?! tooltip)", // not the mod of that name
                    "\\bcaixas? de shulker\\b"), // Caixa de Shulker
            Name.of("block.minecraft.barrel", "\\bbarrels?\\b", "\\bbarri(l|s)\\b"), // Barril
            Name.of("block.minecraft.hopper", "\\bhoppers?\\b", "\\bfuni(l|s)\\b")); // Funil

    @Test
    void portugueseTextsUseMinecraftsBlockNames() throws Exception {
        List<String> wrong = new ArrayList<>();
        int checked = 0;
        for (String namespace : NAMESPACES) {
            JsonObject english = texts(namespace, "en_us");
            JsonObject portuguese = texts(namespace, "pt_br");
            for (String key : english.keySet()) {
                for (Name name : NAMES) {
                    if (!name.english().matcher(english.get(key).getAsString()).find()) {
                        continue;
                    }
                    checked++;
                    String text = portuguese.get(key).getAsString();
                    if (!name.portuguese().matcher(text).find()) {
                        wrong.add(key + " does not name " + name.key() + ": " + text);
                    }
                }
            }
        }
        assertEquals(List.of(), wrong);
        assertTrue(checked > 10, "the texts that name these blocks were found: " + checked);
    }

    private static JsonObject texts(String namespace, String language) throws Exception {
        String path = "/assets/" + namespace + "/lang/" + language + ".json";
        try (var in = new InputStreamReader(VanillaNamesTest.class.getResourceAsStream(path), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(in).getAsJsonObject();
        }
    }
}
