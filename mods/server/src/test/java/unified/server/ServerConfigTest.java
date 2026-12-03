package unified.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;

class ServerConfigTest {
    @Test
    void defaultsAreTheApprovedLimits() {
        ServerConfig d = ServerConfig.defaults();
        assertEquals(new ServerConfig(true, true, 4, 8, 64, 500, false), d);
    }

    @Test
    void defaultsRoundTripThroughTheirOwnFile() {
        List<String> warnings = new ArrayList<>();
        assertEquals(ServerConfig.defaults(), ServerConfig.parse(ServerConfig.defaults().toJson(), warnings));
        assertEquals(List.of(), warnings);
    }

    @Test
    void outOfRangeValuesAreClampedWithAWarningEach() {
        List<String> warnings = new ArrayList<>();
        ServerConfig c = ServerConfig.parse("""
                {"limits": {"requests_per_second": 1000, "burst": 0, "requests_per_tick": 99999,
                 "max_tick_micros": 1}}""", warnings);
        assertEquals(20, c.requestsPerSecond());
        assertEquals(1, c.burst());
        assertEquals(256, c.requestsPerTick());
        assertEquals(50, c.maxTickMicros());
        assertEquals(4, warnings.size());
    }

    @Test
    void wrongTypesAndUnknownKeysFallBackToDefaults() {
        List<String> warnings = new ArrayList<>();
        ServerConfig c = ServerConfig.parse("""
                {"enabled": "yes", "providers": {"trial_spawner_cooldown": 1, "containers": true},
                 "limits": {"burst": 2.5}, "diagnostics": [], "extra": 1}""", warnings);
        assertEquals(ServerConfig.defaults(), c);
        assertEquals(6, warnings.size(), warnings.toString());
    }

    @Test
    void providerAndCompanionCanBeDisabled() {
        ServerConfig c = ServerConfig.parse("{\"enabled\": false, \"providers\": {\"trial_spawner_cooldown\": false}}",
                new ArrayList<>());
        assertEquals(false, c.enabled());
        assertEquals(false, c.trialSpawnerCooldown());
    }

    @Test
    void nonObjectsAreRejected() {
        assertThrows(IllegalStateException.class, () -> ServerConfig.parse("[1]", new ArrayList<>()));
    }

    @Test
    void missingFileIsWrittenOnceAndAnInvalidFileIsLeftUntouched(@TempDir Path dir) throws Exception {
        var logger = LoggerFactory.getLogger("test");
        Path file = dir.resolve("config").resolve(ServerConfig.FILE_NAME);
        assertEquals(ServerConfig.defaults(), ServerConfig.load(file, logger));
        assertTrue(Files.exists(file));
        assertTrue(Files.notExists(file.resolveSibling(ServerConfig.FILE_NAME + ".tmp")));

        Files.writeString(file, "{ broken");
        assertEquals(ServerConfig.defaults(), ServerConfig.load(file, logger));
        assertEquals("{ broken", Files.readString(file));
    }
}
