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
