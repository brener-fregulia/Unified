package unified.qol.core.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import unified.qol.core.FeatureRegistry;
import unified.qol.feature.armorhud.ArmorHudSettings;

/** FR1: Armor HUD on, numbers off by default; existing files get the defaults; choices persist. */
class ArmorHudConfigTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC);

    @TempDir
    Path dir;
    private Path file;
    private FeatureRegistry registry;

    @BeforeEach
    void setUp() {
        file = dir.resolve("config.json");
        registry = FeatureRegistry.builder().register(ConfigFixtures.feature(ArmorHudSettings.DESCRIPTOR)).build();
    }

    private ConfigurationService service() {
        return new ConfigurationService(file, registry, Migrations.production(), new ConfigFileSystem(), CLOCK);
    }

    @Test
    void defaultsAndPersistence() throws IOException {
        Files.writeString(file, """
                {"schemaVersion":1,"features":{"food_hud":{"enabled":false}}}""");
        var service = service();
        assertEquals(LoadStatus.LOADED, service.load());
        FeatureChoice choice = service.choices().get("armor_hud");
        assertTrue(choice.enabled());
        assertFalse(choice.settings().getBoolean(ArmorHudSettings.SHOW_NUMERIC_DURABILITY));
        assertEquals(SaveResult.SAVED, service.save(Map.of("armor_hud",
                choice.withSettings(choice.settings().with(ArmorHudSettings.SHOW_NUMERIC_DURABILITY, true)))));
        assertTrue(Files.readString(file).contains("food_hud"), "unknown entries are kept");
        var reloaded = service();
        reloaded.load();
        assertTrue(reloaded.choices().get("armor_hud").settings()
                .getBoolean(ArmorHudSettings.SHOW_NUMERIC_DURABILITY));
    }

    /** FR1.1: a file written by FR1 (numbers on) keeps that choice and gets the new settings' defaults. */
    @Test
    void anFr1FileGetsTheNewDefaults() throws IOException {
        Files.writeString(file, """
                {"schemaVersion":1,"features":{"armor_hud":{"enabled":true,
                 "settings":{"show_numeric_durability":true}}}}""");
        var service = service();
        assertEquals(LoadStatus.LOADED, service.load());
        var settings = service.choices().get("armor_hud").settings();
        assertTrue(settings.getBoolean(ArmorHudSettings.SHOW_NUMERIC_DURABILITY), "the FR1 choice is kept");
        assertFalse(settings.getBoolean(ArmorHudSettings.SHOW_SLOT_BACKGROUNDS), "backgrounds off by default");
        assertEquals("above", settings.getEnum(ArmorHudSettings.NUMERIC_DURABILITY_POSITION));
        assertEquals("75", settings.getEnum(ArmorHudSettings.NUMERIC_DURABILITY_SCALE));
        // Position and size are kept while numbers are off.
        FeatureChoice choice = service.choices().get("armor_hud");
        assertEquals(SaveResult.SAVED, service.save(Map.of("armor_hud", choice.withSettings(choice.settings()
                .with(ArmorHudSettings.NUMERIC_DURABILITY_POSITION, "below")
                .with(ArmorHudSettings.NUMERIC_DURABILITY_SCALE, "50")
                .with(ArmorHudSettings.SHOW_NUMERIC_DURABILITY, false)))));
        var reloaded = service();
        reloaded.load();
        var kept = reloaded.choices().get("armor_hud").settings();
        assertFalse(kept.getBoolean(ArmorHudSettings.SHOW_NUMERIC_DURABILITY));
        assertEquals("below", kept.getEnum(ArmorHudSettings.NUMERIC_DURABILITY_POSITION));
        assertEquals("50", kept.getEnum(ArmorHudSettings.NUMERIC_DURABILITY_SCALE));
    }
}
