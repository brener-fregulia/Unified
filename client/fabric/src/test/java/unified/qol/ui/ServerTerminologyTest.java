package unified.qol.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * L10N1: the Unified Server texts keep both languages complete and their placeholders equal, and the Brazilian
 * Portuguese ones use the product name "Unified Server" (or "módulo do servidor" for a generic reference), never the
 * literal "companheiro" (docs/architecture/unified-server-companion.md, localization terminology).
 */
class ServerTerminologyTest {
    private static final Pattern PLACEHOLDER = Pattern.compile("%(\\d+\\$)?[sd]");

    private static JsonObject load(String language) throws Exception {
        String path = "/assets/unified_client/lang/" + language + ".json";
        try (var stream = ServerTerminologyTest.class.getResourceAsStream(path)) {
            assertTrue(stream != null, "missing " + path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static List<String> placeholders(String text) {
        Matcher m = PLACEHOLDER.matcher(text);
        List<String> out = new java.util.ArrayList<>();
        while (m.find()) {
            out.add(m.group());
        }
        java.util.Collections.sort(out);
        return out;
    }

    @Test
    void bothLanguagesHaveTheSameKeysAndPlaceholders() throws Exception {
        JsonObject en = load("en_us");
        JsonObject pt = load("pt_br");
        assertEquals(en.keySet(), pt.keySet(), "same translation keys");
        for (String key : en.keySet()) {
            assertEquals(placeholders(en.get(key).getAsString()), placeholders(pt.get(key).getAsString()),
                    "placeholders of " + key);
        }
    }

    @Test
    void portugueseNamesTheProductNotACompanion() throws Exception {
        JsonObject pt = load("pt_br");
        for (String key : pt.keySet()) {
            String text = pt.get(key).getAsString().toLowerCase(java.util.Locale.ROOT);
            assertFalse(text.contains("companheiro"), key + " still says \"companheiro\"");
        }
        assertEquals("Unified Server ativado", pt.get("unified_client.server.config.enabled").getAsString());
        assertEquals("Conexão estabelecida com o Unified Server.",
                pt.get("unified_client.server.state.ready.hint").getAsString());
        assertEquals("Configuração do Unified Server em tempo real (administradores)",
                pt.get("unified_client.server.page.configuration.description").getAsString());
        assertEquals("O Unified Server não respondeu", pt.get("unified_client.server.state.no_answer").getAsString());
        assertEquals("Unified Server", pt.get("unified_client.server.module").getAsString());
    }
}
