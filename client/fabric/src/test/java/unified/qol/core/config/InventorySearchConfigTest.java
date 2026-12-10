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
import unified.qol.feature.inventorysearch.InventorySearchSettings;

/** US2.2: "Search inside containers" defaults ON, a US2.1 configuration loads unchanged, and the choice persists. */
class InventorySearchConfigTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC);
    private static final String KEY = InventorySearchSettings.SEARCH_INSIDE_CONTAINERS;

    @TempDir
    Path dir;
    private Path file;
    private FeatureRegistry registry;

    @BeforeEach
    void setUp() {
        file = dir.resolve("config.json");
        registry = FeatureRegistry.builder().register(ConfigFixtures.feature(InventorySearchSettings.DESCRIPTOR))
                .build();
    }

    private ConfigurationService service() {
        return new ConfigurationService(file, registry, Migrations.production(), new ConfigFileSystem(), CLOCK);
    }

    @Test
    void defaultsOnWithoutAFile() {
        var service = service();
        service.load();
        assertTrue(service.choices().get("inventory_search").settings().getBoolean(KEY));
    }

    @Test
    void aUs21ConfigurationKeepsItsSwitchAndGetsTheDefault() throws IOException {
        Files.writeString(file, """
                {"schemaVersion":1,"features":{"inventory_search":{"enabled":false}}}""");
        var service = service();
        assertEquals(LoadStatus.LOADED, service.load());
        FeatureChoice choice = service.choices().get("inventory_search");
        assertFalse(choice.enabled(), "the saved switch is kept");
        assertTrue(choice.settings().getBoolean(KEY), "the new setting starts ON");
    }

    @Test
    void choicePersists() {
        var service = service();
        service.load();
        FeatureChoice choice = service.choices().get("inventory_search");
        assertEquals(SaveResult.SAVED, service.save(Map.of("inventory_search",
                choice.withSettings(choice.settings().with(KEY, false)))));
        var reloaded = service();
        assertEquals(LoadStatus.LOADED, reloaded.load());
        assertFalse(reloaded.choices().get("inventory_search").settings().getBoolean(KEY));
    }
}
