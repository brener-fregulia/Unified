package unified.optimizations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * Optimizations' own files and translations. Its metadata is now the client's (ClientDescriptorTest) and its
 * independence from QoL is a source rule (ComponentBoundariesTest).
 */
class FoundationTest {
    private JsonObject json(String resource) throws Exception {
        try (InputStream in = getClass().getResourceAsStream(resource)) {
            return new Gson().fromJson(new String(in.readAllBytes(), StandardCharsets.UTF_8), JsonObject.class);
        }
    }

    @Test
    void javaCallsTheKotlinStartupReport() {
        String message = StartupReport.message(Path.of("config"));
        assertTrue(message.endsWith(OptimizationsPaths.configDirectory(Path.of("config")).toString()));
    }

    @Test
    void ownsItsConfigurationDirectory() {
        Path config = Path.of("config");
        assertEquals(config.resolve("unified_optimizations"), OptimizationsPaths.configDirectory(config));
        assertEquals(config.resolve("unified_optimizations").resolve("config.json"),
                OptimizationsPaths.configFile(config));
        assertFalse(OptimizationsPaths.configDirectory(config).startsWith(config.resolve("qol_unified")));
    }

    @Test
    void textsExistInEnglishAndPortuguese() throws Exception {
        var en = json("/assets/unified_optimizations/lang/en_us.json").keySet();
        var pt = json("/assets/unified_optimizations/lang/pt_br.json").keySet();
        assertEquals(en, pt);
        assertTrue(en.contains("modmenu.nameTranslation.unified_optimizations"));
        for (var feature : unified.optimizations.core.OptimizationFeatures.ALL) {
            assertTrue(en.contains(feature.getNameKey()) && en.contains(feature.getDescriptionKey()), feature.getId());
            assertTrue(en.contains(feature.getCategory().getNameKey()), feature.getId());
        }
    }
}
