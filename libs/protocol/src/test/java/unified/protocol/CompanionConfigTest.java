package unified.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import unified.protocol.server.CompanionConfig;

/** The companion policy shared by Fabric and Paper (SC4); the platforms only parse the JSON text. */
class CompanionConfigTest {
    @Test
    void defaultsAreTheApprovedLimits() {
        assertEquals(new CompanionConfig(true, true, false, 4, 8, 64, 500, false), CompanionConfig.defaults());
    }

    /**
     * SA4.1 [Approved 2026-12-20, PO]: Shulker Access's own budget defaults to 1500 µs, also for files written before it
     * existed (they lack the key); an explicit value is kept, and {@code max_tick_micros} is unaffected either way.
     */
    @Test
    void shulkerAccessBudgetDefaultsTo1500AndKeepsExplicitValues() {
        assertEquals(1500, CompanionConfig.defaults().shulkerAccessTickMicros());
        assertEquals(500, CompanionConfig.defaults().maxTickMicros());
        List<String> warnings = new ArrayList<>();
        CompanionConfig older = CompanionConfig.parse(Map.of("limits", Map.of("requests_per_second", 4.0,
                "burst", 8.0, "requests_per_tick", 64.0, "max_tick_micros", 500.0)), warnings);
        assertEquals(1500, older.shulkerAccessTickMicros(), "a file from before SA4.1 gets the new default");
        assertEquals(500, older.maxTickMicros());
        CompanionConfig lowered = CompanionConfig.parse(Map.of("limits", Map.of("max_tick_micros", 200.0,
                "shulker_access_tick_micros", 700.0)), warnings);
        assertEquals(700, lowered.shulkerAccessTickMicros(), "an explicit value is respected");
        assertEquals(200, lowered.maxTickMicros(), "and the general budget keeps its own");
        assertEquals(List.of(), warnings);
        CompanionConfig clamped = CompanionConfig.parse(Map.of("limits", Map.of("shulker_access_tick_micros",
                9000.0)), warnings);
        assertEquals(CompanionConfig.MAX_MICROS, clamped.shulkerAccessTickMicros());
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(CompanionConfig.defaults().toJson().contains("\"shulker_access_tick_micros\": 1500"));
    }

    @Test
    void outOfRangeValuesAreClampedWithAWarningEach() {
        List<String> warnings = new ArrayList<>();
        CompanionConfig c = CompanionConfig.parse(Map.of("limits", Map.of("requests_per_second", 1000.0, "burst", 0.0,
                "requests_per_tick", 99999.0, "max_tick_micros", 1.0)), warnings);
        assertEquals(20, c.requestsPerSecond());
        assertEquals(1, c.burst());
        assertEquals(256, c.requestsPerTick());
        assertEquals(50, c.maxTickMicros());
        assertEquals(4, warnings.size());
    }

    @Test
    void wrongTypesAndUnknownKeysFallBackToDefaults() {
        List<String> warnings = new ArrayList<>();
        CompanionConfig c = CompanionConfig.parse(Map.of("enabled", "yes",
                "providers", Map.of("trial_spawner_cooldown", 1.0, "containers", true),
                "limits", Map.of("burst", 2.5), "diagnostics", List.of(), "extra", 1.0), warnings);
        assertEquals(CompanionConfig.defaults(), c);
        assertEquals(6, warnings.size(), warnings.toString());
    }

    @Test
    void providerAndCompanionCanBeDisabled() {
        CompanionConfig c = CompanionConfig.parse(Map.of("enabled", false,
                "providers", Map.of("trial_spawner_cooldown", false)), new ArrayList<>());
        assertFalse(c.enabled());
        assertFalse(c.trialSpawnerCooldown());
    }

    @Test
    void nonObjectsAreRejected() {
        assertThrows(IllegalStateException.class, () -> CompanionConfig.parse(List.of(1.0), new ArrayList<>()));
        assertThrows(IllegalStateException.class, () -> CompanionConfig.parse(null, new ArrayList<>()));
    }

    @Test
    void parserFailuresLeaveTheFileAndUseDefaults(@TempDir Path dir) throws Exception {
        List<String> warnings = new ArrayList<>();
        Path file = dir.resolve("x").resolve("config.json");
        assertEquals(CompanionConfig.defaults(), CompanionConfig.load(file, json -> {
            throw new AssertionError("not parsed when missing");
        }, warnings::add));
        assertTrue(Files.readString(file).contains("\"requests_per_second\": 4"));
        Files.writeString(file, "{ broken");
        assertEquals(CompanionConfig.defaults(), CompanionConfig.load(file, json -> {
            throw new IllegalArgumentException("bad json");
        }, warnings::add));
        assertEquals("{ broken", Files.readString(file));
        assertEquals(1, warnings.size());
    }
}
