package unified.optimizations.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OptimizationsConfigTest {
    @TempDir
    Path dir;

    private Path file() {
        return dir.resolve("unified_optimizations").resolve("config.json");
    }

    @Test
    void missingFileUsesDefaultsAndWritesNothing() {
        OptimizationsConfig state = Optimizations.startForTest(file());
        assertEquals(OptimizationsConfig.LoadStatus.MISSING, state.status());
        assertTrue(Optimizations.isActive("fast_ip_ping"), "Fast IP Ping on by default");
        assertTrue(Optimizations.isActive("fast_quit"), "FastQuit on by default (Q-FQ1, 2026-11-30)");
        assertFalse(Files.exists(file()));
    }

    @Test
    void choicesPersistIndependentlyAndApplyOnlyAfterSaving() throws Exception {
        Path file = file();
        Optimizations.startForTest(file);
        assertNull(Optimizations.setEnabled("fast_quit", false));
        assertFalse(Optimizations.isActive("fast_quit"));
        assertTrue(Optimizations.isActive("fast_ip_ping"), "the other feature is untouched");
        Optimizations.startForTest(file);
        assertFalse(Optimizations.isEnabled("fast_quit"), "an explicit off is reloaded from disk, not the default");
        String json = Files.readString(file);
        assertTrue(json.contains("\"schemaVersion\": 1") && json.contains("\"fast_quit\""));
        assertFalse(json.contains("fast_ip_ping"), "only explicit choices are stored");
        try (Stream<Path> files = Files.list(file.getParent())) {
            assertTrue(files.noneMatch(p -> p.getFileName().toString().endsWith(".tmp")));
        }
    }

    @Test
    void unknownContentIsPreserved() throws Exception {
        Path file = file();
        Files.createDirectories(file.getParent());
        Files.writeString(file,
                "{\"schemaVersion\":1,\"custom\":{\"a\":1},\"features\":{\"future_feature\":{\"enabled\":true,\"x\":2}}}");
        Optimizations.startForTest(file);
        assertNull(Optimizations.setEnabled("fast_ip_ping", false));
        String json = Files.readString(file);
        assertTrue(json.contains("\"custom\"") && json.contains("future_feature") && json.contains("\"x\": 2"));
    }

    @Test
    void invalidValuesFallBackToDefaults() throws Exception {
        Path file = file();
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{\"schemaVersion\":1,\"features\":{\"fast_ip_ping\":{\"enabled\":\"yes\"},\"fast_quit\":3}}");
        Optimizations.startForTest(file);
        assertTrue(Optimizations.isEnabled("fast_ip_ping"));
        assertTrue(Optimizations.isEnabled("fast_quit"), "an invalid value is no choice: the default");
    }

    @Test
    void anExplicitOffFromBeforeTheNewDefaultIsKeptAndNotRewritten() throws Exception {
        Path file = file();
        Files.createDirectories(file.getParent());
        String text = "{\"schemaVersion\":1,\"features\":{\"fast_quit\":{\"enabled\":false}}}";
        Files.writeString(file, text);
        Optimizations.startForTest(file);
        assertFalse(Optimizations.isEnabled("fast_quit"), "the player's off survives the default change");
        assertTrue(Optimizations.isEnabled("fast_ip_ping"));
        assertEquals(text, Files.readString(file), "starting writes nothing");
    }

    @Test
    void anUnreadableFileIsKeptAsideNotSilentlyOverwritten() throws Exception {
        Path file = file();
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{ not json");
        OptimizationsConfig config = Optimizations.startForTest(file);
        assertEquals(OptimizationsConfig.LoadStatus.INVALID, config.status());
        assertEquals("{ not json", Files.readString(file), "untouched until the player changes a setting");
        assertNull(Optimizations.setEnabled("fast_quit", true));
        assertEquals("{ not json", Files.readString(file.resolveSibling("config.json.invalid")));
        assertTrue(Files.readString(file).contains("fast_quit"));
    }

    /** MV1 configuration contract: a second unreadable file never replaces the first set-aside copy. */
    @Test
    void earlierUnreadableCopiesAreNeverReplaced() throws Exception {
        Path file = file();
        Files.createDirectories(file.getParent());
        Files.writeString(file.resolveSibling("config.json.invalid"), "first");
        Files.writeString(file, "{ second");
        Optimizations.startForTest(file);
        assertNull(Optimizations.setEnabled("fast_quit", true));
        assertEquals("first", Files.readString(file.resolveSibling("config.json.invalid")));
        assertEquals("{ second", Files.readString(file.resolveSibling("config.json.invalid.2")));
    }

    @Test
    void aNewerFileIsNeverRewrittenAndTheChangeIsNotApplied() throws Exception {
        Path file = file();
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{\"schemaVersion\":99}");
        Optimizations.startForTest(file);
        assertNotNull(Optimizations.setEnabled("fast_quit", false));
        assertTrue(Optimizations.isEnabled("fast_quit"), "a failed save is not applied");
        assertEquals("{\"schemaVersion\":99}", Files.readString(file));
    }

    @Test
    void aConflictingModKeepsTheFeatureInactiveButRemembersTheChoice() {
        Path file = file();
        Optimizations.startForTest(file, Set.of("fastipping"));
        assertTrue(Optimizations.isEnabled("fast_ip_ping"));
        assertFalse(Optimizations.isActive("fast_ip_ping"));
        assertEquals(List.of("fastipping"), Optimizations.conflictsOf("fast_ip_ping"));
        Optimizations.startForTest(file, Set.of("fastquit"));
        Optimizations.setEnabled("fast_quit", true);
        assertFalse(Optimizations.isActive("fast_quit"), "FastQuit (the original) does the same job");
    }
}
