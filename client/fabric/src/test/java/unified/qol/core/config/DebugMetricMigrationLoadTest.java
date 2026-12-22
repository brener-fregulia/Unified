package unified.qol.core.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import unified.qol.core.FeatureRegistry;
import unified.qol.core.debug.DebugMetricMigration;
import unified.qol.feature.enhanceddebug.EnhancedDebugSettings;
import unified.qol.feature.foodhud.FoodHudSettings;

/** The real load path (enhanced-debug-v1.md §6.6): backup, schema 2, debug-profile.json read and left untouched. */
class DebugMetricMigrationLoadTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-22T12:00:00Z"), ZoneOffset.UTC);

    @TempDir
    Path gameDir;

    private final FeatureRegistry registry = FeatureRegistry.builder()
            .register(ConfigFixtures.feature(FoodHudSettings.DESCRIPTOR))
            .register(ConfigFixtures.feature(EnhancedDebugSettings.DESCRIPTOR))
            .build();

    private ConfigurationService service(Path file) {
        return new ConfigurationService(file, registry, DebugMetricMigration.production(gameDir),
                new ConfigFileSystem(), CLOCK);
    }

    @Test
    @SuppressWarnings("unchecked")
    void schemaOneConfigurationMigratesOnceAndKeepsTheVanillaProfile() throws IOException {
        Path profile = gameDir.resolve("debug-profile.json");
        String profileJson = "{\"custom\":{\"qol_unified:food_hud\":\"alwaysOn\",\"minecraft:fps\":\"inOverlay\"}}";
        Files.writeString(profile, profileJson);
        Path file = gameDir.resolve("config").resolve("qol_unified").resolve("config.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{\"schemaVersion\":1,\"features\":{\"food_hud\":{\"enabled\":true,\"settings\":"
                + "{\"debug_info\":true,\"tooltip\":\"shift\"}},\"enhanced_debug\":{\"settings\":{\"colors\":"
                + "{\"qol_unified:food_hud\":{\"rgb\":43520}}}}}}");

        ConfigurationService service = service(file);
        assertEquals(LoadStatus.MIGRATED, service.load());
        var metrics = (Map<String, Map<String, Object>>) service.choices().get(EnhancedDebugSettings.ID).settings()
                .get(EnhancedDebugSettings.METRICS);
        assertEquals(Map.of("mode", "always", "rgb", 43520), metrics.get("food_hud"));
        assertFalse(metrics.containsKey("entity_count"), "entity count stays at its (new) default");
        assertEquals("shift", service.choices().get(FoodHudSettings.ID).settings().getEnum("tooltip"));
        assertEquals(SaveResult.SAVED, service.save(Map.of()));

        JsonObject saved = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        assertEquals(2, saved.get("schemaVersion").getAsInt());
        assertFalse(saved.getAsJsonObject("features").getAsJsonObject("food_hud").getAsJsonObject("settings")
                .has("debug_info"));
        assertEquals(profileJson, Files.readString(profile), "debug-profile.json only read");
        assertTrue(Files.list(file.resolveSibling("backups")).findAny().isPresent(), "pre-migration backup");

        // A later change back to the default is not undone: schema 2 never migrates again.
        ConfigurationService again = service(file);
        assertEquals(LoadStatus.LOADED, again.load());
    }

    @Test
    void missingConfigurationUsesTheNewDefaults() {
        ConfigurationService service = service(gameDir.resolve("absent.json"));
        assertEquals(LoadStatus.MISSING, service.load());
        assertEquals(Map.of(), service.choices().get(EnhancedDebugSettings.ID).settings()
                .get(EnhancedDebugSettings.METRICS));
    }
}
