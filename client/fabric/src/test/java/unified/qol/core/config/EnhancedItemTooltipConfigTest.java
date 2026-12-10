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
import unified.qol.feature.itemtooltip.EnhancedItemTooltipSettings;

/** FR1: every Enhanced Item Tooltip default ON; existing files get the defaults; choices persist. */
class EnhancedItemTooltipConfigTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC);

    @TempDir
    Path dir;
    private Path file;
    private FeatureRegistry registry;

    @BeforeEach
    void setUp() {
        file = dir.resolve("config.json");
        registry = FeatureRegistry.builder().register(ConfigFixtures.feature(EnhancedItemTooltipSettings.DESCRIPTOR)).build();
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
        FeatureChoice choice = service.choices().get("enhanced_item_tooltip");
        assertTrue(choice.enabled());
        assertTrue(choice.settings().getBoolean(EnhancedItemTooltipSettings.SHOW_DURABILITY));
        assertTrue(choice.settings().getBoolean(EnhancedItemTooltipSettings.SHOW_MAX_ENCHANTMENT_LEVELS));
        assertTrue(choice.settings().getBoolean(EnhancedItemTooltipSettings.USE_ROMAN_NUMERALS));
        assertEquals(SaveResult.SAVED, service.save(Map.of("enhanced_item_tooltip",
                choice.withSettings(choice.settings().with(EnhancedItemTooltipSettings.USE_ROMAN_NUMERALS, false)))));
        assertTrue(Files.readString(file).contains("food_hud"), "unknown entries are kept");
        var reloaded = service();
        reloaded.load();
        assertFalse(reloaded.choices().get("enhanced_item_tooltip").settings()
                .getBoolean(EnhancedItemTooltipSettings.USE_ROMAN_NUMERALS));
    }
}
