package unified.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import unified.protocol.server.CompanionConfig;

/** Fabric's file and its Gson parsing feed the shared {@link CompanionConfig} validation (tested in the library). */
class ConfigFileTest {
    private static Object gson(String json) {
        return new Gson().fromJson(json, Object.class);
    }

    @Test
    void defaultsRoundTripThroughGson() {
        List<String> warnings = new ArrayList<>();
        assertEquals(CompanionConfig.defaults(), CompanionConfig.parse(gson(CompanionConfig.defaults().toJson()),
                warnings));
        assertEquals(List.of(), warnings);
    }

    @Test
    void gsonNumbersAndTypesAreValidated() {
        List<String> warnings = new ArrayList<>();
        CompanionConfig c = CompanionConfig.parse(gson("""
                {"enabled": "yes", "providers": {"trial_spawner_cooldown": 1, "containers": true},
                 "limits": {"burst": 2.5, "requests_per_second": 1000}, "diagnostics": [], "extra": 1}"""), warnings);
        assertEquals(20, c.requestsPerSecond());
        assertEquals(CompanionConfig.defaults().burst(), c.burst());
        assertEquals(7, warnings.size(), warnings.toString());
    }

    @Test
    void missingFileIsWrittenOnceAndAnInvalidFileIsLeftUntouched(@TempDir Path dir) throws Exception {
        List<String> warnings = new ArrayList<>();
        Path file = dir.resolve("config").resolve(unified.server.common.CompanionHost.CONFIG_FILE);
        assertEquals(CompanionConfig.defaults(), CompanionConfig.load(file, ConfigFileTest::gson, warnings::add));
        assertTrue(Files.exists(file));
        assertTrue(Files.notExists(file.resolveSibling(unified.server.common.CompanionHost.CONFIG_FILE + ".tmp")));
        assertEquals(List.of(), warnings);

        Files.writeString(file, "{ broken");
        assertEquals(CompanionConfig.defaults(), CompanionConfig.load(file, ConfigFileTest::gson, warnings::add));
        assertEquals("{ broken", Files.readString(file));
        assertEquals(1, warnings.size());
    }
}
