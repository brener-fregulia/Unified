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
import unified.qol.feature.effecthud.EffectHudSettings;

/** EH1: defaults ON, existing files get the defaults, unknown entries survive, choices persist. */
class EffectHudConfigTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC);

    @TempDir
    Path dir;
    private Path file;
    private FeatureRegistry registry;

    @BeforeEach
    void setUp() {
        file = dir.resolve("config.json");
        registry = FeatureRegistry.builder().register(ConfigFixtures.feature(EffectHudSettings.DESCRIPTOR)).build();
    }

    private ConfigurationService service() {
        return new ConfigurationService(file, registry, Migrations.production(), new ConfigFileSystem(), CLOCK);
    }

    @Test
    void anOlderFileGetsEveryDefaultAndKeepsUnknownEntries() throws IOException {
        Files.writeString(file, """
                {"schemaVersion":1,"features":{"effect_hud":{"enabled":true,"settings":{"show_duration_bar":false}},
                 "some_future_feature":{"enabled":false,"settings":{"x":[1]}}}}""");
        var service = service();
        assertEquals(LoadStatus.LOADED, service.load());
        var s = service.choices().get("effect_hud").settings();
        assertFalse(s.getBoolean(EffectHudSettings.SHOW_DURATION_BAR));
        assertTrue(s.getBoolean(EffectHudSettings.SHOW_EFFECT_LEVEL));
        assertTrue(s.getBoolean(EffectHudSettings.USE_ROMAN_NUMERALS), "the number format gets its default");
        assertTrue(s.getBoolean(EffectHudSettings.EXPIRATION_WARNING));
        FeatureChoice choice = service.choices().get("effect_hud");
        assertEquals(SaveResult.SAVED, service.save(Map.of("effect_hud",
                choice.withSettings(choice.settings().with(EffectHudSettings.USE_ROMAN_NUMERALS, false)
                        .with(EffectHudSettings.EXPIRATION_WARNING, false)))));
        assertTrue(Files.readString(file).contains("some_future_feature"), "unknown entries are kept");
        var reloaded = service();
        assertEquals(LoadStatus.LOADED, reloaded.load());
        var r = reloaded.choices().get("effect_hud").settings();
        assertFalse(r.getBoolean(EffectHudSettings.USE_ROMAN_NUMERALS));
        assertFalse(r.getBoolean(EffectHudSettings.SHOW_DURATION_BAR));
        assertFalse(r.getBoolean(EffectHudSettings.EXPIRATION_WARNING));
    }

    @Test
    void noFileMeansEverythingOn() {
        var service = service();
        service.load();
        var s = service.choices().get("effect_hud").settings();
        assertTrue(service.choices().get("effect_hud").enabled());
        assertTrue(s.getBoolean(EffectHudSettings.SHOW_DURATION_BAR) && s.getBoolean(EffectHudSettings.SHOW_EFFECT_LEVEL)
                && s.getBoolean(EffectHudSettings.USE_ROMAN_NUMERALS));
    }
}
