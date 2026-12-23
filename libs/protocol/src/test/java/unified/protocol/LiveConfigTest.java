package unified.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.ConfigFile;
import unified.protocol.server.ConfigKey;
import unified.protocol.server.LiveConfig;
import unified.protocol.server.LiveConfig.Status;

/**
 * Live configuration (SC9.1): the key registry, strict validation, tree-preserving atomic persistence with a backup,
 * rollback of the file and the configuration on write or apply failures, revisions, reload and audit lines.
 */
class LiveConfigTest {
    @TempDir
    Path dir;

    private final List<String> info = new ArrayList<>();
    private final List<String> warn = new ArrayList<>();
    private final List<CompanionConfig[]> applied = new ArrayList<>();
    private RuntimeException applyFailure;

    private static final LiveConfig.Actor STEVE = LiveConfig.Actor.player("Steve",
            UUID.fromString("00000000-0000-0000-0000-000000000042"));

    private static final String FILE_TEXT = """
            {
              "enabled": true,
              "comment_by_admin": "keep me",
              "providers": {
                "trial_spawner_cooldown": true,
                "shulker_summary": false,
                "future_provider": {"radius": 4.50, "ids": ["a", "b"]}
              },
              "limits": {
                "requests_per_second": 4,
                "burst": 8,
                "requests_per_tick": 64,
                "max_tick_micros": 500
              },
              "diagnostics": {
                "log_rejections": false
              },
              "big": 12345678901234567890
            }
            """;

    private Path file() {
        return dir.resolve("unified-server.json");
    }

    private LiveConfig live(ConfigFile.Io io) throws IOException {
        CompanionConfig.Loaded loaded = CompanionConfig.loadReport(file(), TestJson::parse);
        return new LiveConfig(loaded, new ConfigFile(file(), TestJson::parse, io), (previous, next) -> {
            applied.add(new CompanionConfig[] {previous, next});
            RuntimeException failure = applyFailure;
            applyFailure = null;
            if (failure != null) {
                throw failure;
            }
        }, new LiveConfig.Log() {
            @Override
            public void info(String line) {
                info.add(line);
            }

            @Override
            public void warn(String line) {
                warn.add(line);
            }
        });
    }

    private LiveConfig withFile() throws IOException {
        Files.writeString(file(), FILE_TEXT);
        return live(ConfigFile.FILES);
    }

    private String text() throws IOException {
        return Files.readString(file(), StandardCharsets.UTF_8);
    }

    @Test
    void registryCoversEveryKeyOfTheFile() {
        assertEquals(List.of("enabled", "providers.trial_spawner_cooldown", "providers.shulker_summary",
                "providers.entity_owner", "providers.entity_owner_names", "providers.block_progress", "providers.entity_timers", "providers.shulker_access", "limits.requests_per_second", "limits.burst", "limits.requests_per_tick", "limits.max_tick_micros",
                "limits.shulker_access_tick_micros", "diagnostics.log_rejections", "updates.check"), ConfigKey.keys());
        CompanionConfig strict = CompanionConfig.parseStrict(TestJson.parse(CompanionConfig.defaults().toJson()))
                .config();
        assertEquals(CompanionConfig.defaults(), strict);
        CompanionConfig c = CompanionConfig.defaults();
        for (ConfigKey key : ConfigKey.values()) {
            Object value = key.integer() ? (Object) key.max() : (Object) !((Boolean) key.get(c));
            CompanionConfig changed = key.with(c, value);
            assertEquals(value, key.get(changed), key.key());
            for (ConfigKey other : ConfigKey.values()) {
                if (other != key) {
                    assertEquals(other.get(c), other.get(changed), key + " changed " + other);
                }
            }
        }
    }

    @Test
    void valuesAreParsedStrictly() {
        assertEquals(true, ConfigKey.SHULKER_SUMMARY.parse("TRUE"));
        assertEquals(false, ConfigKey.ENABLED.parse("false"));
        assertEquals(20, ConfigKey.REQUESTS_PER_SECOND.parse("20"));
        assertEquals(50, ConfigKey.MAX_TICK_MICROS.parse("50"));
        for (String bad : List.of("yes", "1", "", "on")) {
            assertThrows(IllegalArgumentException.class, () -> ConfigKey.ENABLED.parse(bad), bad);
        }
        for (String bad : List.of("21", "0", "4.0", "4.5", "-1", "1e1", "x", "99999999999", " 4")) {
            assertThrows(IllegalArgumentException.class, () -> ConfigKey.REQUESTS_PER_SECOND.parse(bad), bad);
        }
        assertEquals(List.of("true", "false"), ConfigKey.LOG_REJECTIONS.suggestions());
        assertEquals(List.of("8", "1", "64"), ConfigKey.BURST.suggestions());
    }

    @Test
    void setPersistsAtomicallyKeepsUnknownKeysAndAudits() throws IOException {
        LiveConfig live = withFile();
        LiveConfig.Outcome outcome = live.set(STEVE, "providers.shulker_summary", "true");
        assertEquals(Status.OK, outcome.status(), outcome.lines().toString());
        assertEquals(2, live.revision());
        assertTrue(live.config().shulkerSummary());
        assertEquals(List.of("Config updated (revision 2)", "providers.shulker_summary: false -> true"),
                outcome.lines().subList(0, 2));
        assertTrue(outcome.lines().stream().anyMatch(l -> l.contains("Third-party protection")));
        // Applied once, from the previous to the new configuration.
        assertEquals(1, applied.size());
        assertFalse(applied.getFirst()[0].shulkerSummary());
        assertTrue(applied.getFirst()[1].shulkerSummary());
        // The file: the key changed, everything else (unknown keys, nested data, numbers' text, order) kept.
        String text = text();
        Map<?, ?> tree = (Map<?, ?>) TestJson.parse(text);
        assertEquals(List.of("enabled", "comment_by_admin", "providers", "limits", "diagnostics", "big"),
                List.copyOf(tree.keySet()));
        assertEquals("keep me", tree.get("comment_by_admin"));
        assertTrue(text.contains("\"radius\": 4.50"), text);
        assertTrue(text.contains("12345678901234567890"), text);
        assertTrue(text.contains("\"shulker_summary\": true"), text);
        assertEquals(CompanionConfig.parseStrict(tree).config(), live.config());
        // The previous file is the backup; no temporary file is left.
        assertEquals(FILE_TEXT, Files.readString(dir.resolve("unified-server.json.bak")));
        assertFalse(Files.exists(dir.resolve("unified-server.json.tmp")));
        // One audit line naming the actor.
        assertEquals(List.of("Unified Server configuration revision 2: providers.shulker_summary false -> true by "
                + "Steve (00000000-0000-0000-0000-000000000042) via command"), info);
        assertEquals(CompanionConfig.Origin.FILE, live.loaded().origin());
        assertTrue(live.loaded().warnings().isEmpty());
    }

    @Test
    void invalidUnknownAndUnchangedValuesChangeNothing() throws IOException {
        LiveConfig live = withFile();
        assertEquals(Status.INVALID, live.set(STEVE, "limits.burst", "65").status());
        assertEquals(Status.INVALID, live.set(STEVE, "limits.burst", "8.0").status());
        assertEquals(Status.INVALID, live.set(STEVE, "enabled", "yes").status());
        LiveConfig.Outcome unknown = live.set(STEVE, "providers.containers", "true");
        assertEquals(Status.UNKNOWN_KEY, unknown.status());
        assertTrue(unknown.lines().getFirst().contains("providers.shulker_summary"));
        LiveConfig.Outcome same = live.set(STEVE, "limits.burst", "8");
        assertEquals(Status.UNCHANGED, same.status());
        assertTrue(same.success());
        assertEquals(FILE_TEXT, text());
        assertFalse(Files.exists(dir.resolve("unified-server.json.bak")));
        assertEquals(1, live.revision());
        assertTrue(applied.isEmpty());
        assertTrue(info.isEmpty());
    }

    @Test
    void aFailedWriteLeavesTheFileAndTheConfiguration() throws IOException {
        Files.writeString(file(), FILE_TEXT);
        FailingIo io = new FailingIo();
        io.failMove = true;
        LiveConfig live = live(io);
        LiveConfig.Outcome outcome = live.set(STEVE, "limits.requests_per_second", "2");
        assertEquals(Status.FAILED, outcome.status());
        assertFalse(outcome.success());
        assertEquals(FILE_TEXT, text());
        assertFalse(Files.exists(dir.resolve("unified-server.json.tmp")), "temporary file removed");
        assertEquals(4, live.config().requestsPerSecond());
        assertEquals(1, live.revision());
        assertTrue(applied.isEmpty());
        assertEquals(1, warn.size(), warn.toString());
    }

    @Test
    void aFailedApplicationRollsBackTheFileAndTheConfiguration() throws IOException {
        LiveConfig live = withFile();
        applyFailure = new IllegalStateException("boom");
        LiveConfig.Outcome outcome = live.set(STEVE, "limits.requests_per_second", "2");
        assertEquals(Status.FAILED, outcome.status());
        assertTrue(outcome.lines().getFirst().contains("previous configuration is back"), outcome.lines().toString());
        assertEquals(FILE_TEXT, text(), "file restored");
        assertEquals(FILE_TEXT, Files.readString(dir.resolve("unified-server.json.bak")), "never the rejected content");
        assertEquals(4, live.config().requestsPerSecond());
        assertEquals(1, live.revision());
        // Applied, failed, then restored with the arguments swapped.
        assertEquals(2, applied.size());
        assertEquals(2, applied.get(0)[1].requestsPerSecond());
        assertEquals(2, applied.get(1)[0].requestsPerSecond());
        assertEquals(4, applied.get(1)[1].requestsPerSecond());
        assertTrue(info.isEmpty(), "no audit line for a change that did not happen");
    }

    /**
     * TR1.1 (coverage): the change cannot be applied and the disk then refuses to take the old file back. The answer must
     * say so and name the backup, which still holds the previous content; the configuration in memory is the old one.
     */
    @Test
    void aFailedRollbackOfTheFileIsReportedWithItsBackup() throws IOException {
        Files.writeString(file(), FILE_TEXT);
        FailingIo io = new FailingIo();
        io.failMoveAfter = 1;
        LiveConfig live = live(io);
        applyFailure = new IllegalStateException("boom");
        LiveConfig.Outcome outcome = live.set(STEVE, "limits.requests_per_second", "2");
        assertEquals(Status.FAILED, outcome.status());
        String line = outcome.lines().getFirst();
        assertTrue(line.contains("restoring unified-server.json failed") && line.contains("unified-server.json.bak"), line);
        assertEquals(4, live.config().requestsPerSecond());
        assertEquals(1, live.revision());
        assertEquals(FILE_TEXT, Files.readString(dir.resolve("unified-server.json.bak")));
        assertTrue(info.isEmpty());
    }

    @Test
    void setCreatesAMissingFileAndRefusesABrokenOne() throws IOException {
        LiveConfig live = live(ConfigFile.FILES); // creates the default file
        Files.delete(file());
        assertEquals(Status.OK, live.set(LiveConfig.Actor.console(), "enabled", "false").status());
        assertFalse(CompanionConfig.parseStrict(TestJson.parse(text())).config().enabled());
        assertEquals("Unified Server configuration revision 2: enabled true -> false by console via console",
                info.getLast());

        Files.writeString(file(), "{\"providers\": 5}");
        LiveConfig.Outcome section = live.set(STEVE, "providers.shulker_summary", "true");
        assertEquals(Status.FAILED, section.status());
        assertTrue(section.lines().getFirst().contains("providers is not an object"), section.lines().toString());
        Files.writeString(file(), "{not json");
        assertEquals(Status.FAILED, live.set(STEVE, "providers.shulker_summary", "true").status());
        assertEquals("{not json", text());
        assertEquals(2, live.revision());
    }

    @Test
    void reloadAppliesAValidFileAndRefusesAnInvalidOne() throws IOException {
        LiveConfig live = withFile();
        Files.writeString(file(), FILE_TEXT.replace("\"burst\": 8", "\"burst\": 16")
                .replace("\"trial_spawner_cooldown\": true", "\"trial_spawner_cooldown\": false"));
        LiveConfig.Outcome outcome = live.reload(LiveConfig.Actor.console());
        assertEquals(Status.OK, outcome.status(), outcome.lines().toString());
        assertEquals(16, live.config().burst());
        assertFalse(live.config().trialSpawnerCooldown());
        assertEquals(2, live.revision(), "one revision per reload");
        assertEquals(List.of("Reloaded config (revision 2)", "providers.trial_spawner_cooldown: true -> false",
                "limits.burst: 8 -> 16"), outcome.lines().subList(0, 3));
        assertEquals(2, info.size(), "one audit line per changed key");
        assertTrue(outcome.lines().contains("Kept providers.future_provider (not used by this version)"),
                outcome.lines().toString());
        assertTrue(outcome.lines().contains("Kept comment_by_admin (not used by this version)"));
        assertTrue(outcome.lines().stream().anyMatch(l -> l.contains("answer UNSUPPORTED")));

        String edited = FILE_TEXT.replace("\"requests_per_tick\": 64", "\"requests_per_tick\": 9999")
                .replace("\"enabled\": true", "\"enabled\": \"yes\"");
        Files.writeString(file(), edited);
        LiveConfig.Outcome refused = live.reload(STEVE);
        assertEquals(Status.INVALID, refused.status());
        assertEquals(3, refused.lines().size(), refused.lines().toString());
        assertEquals(16, live.config().burst(), "nothing changed");
        assertEquals(64, live.config().requestsPerTick());
        assertEquals(2, live.revision());
        assertEquals(edited, text(), "the file is never rewritten by reload");

        Files.writeString(file(), FILE_TEXT.replace("\"burst\": 8", "\"burst\": 16")
                .replace("\"trial_spawner_cooldown\": true", "\"trial_spawner_cooldown\": false"));
        assertEquals(Status.UNCHANGED, live.reload(STEVE).status());
        Files.writeString(file(), "[1]");
        assertEquals(Status.INVALID, live.reload(STEVE).status());
        Files.delete(file());
        assertEquals(Status.INVALID, live.reload(STEVE).status());
        assertEquals(2, live.revision());
    }

    @Test
    void effectsNeverClaimLiveDiscovery() {
        CompanionConfig on = CompanionConfig.defaults();
        CompanionConfig off = ConfigKey.ENABLED.with(on, false);
        List<String> enabling = outcomeLines(off, on);
        assertTrue(enabling.stream().anyMatch(l -> l.contains("Connected players must reconnect")),
                enabling.toString());
        List<String> provider = outcomeLines(on, ConfigKey.SHULKER_SUMMARY.with(on, true));
        assertTrue(provider.stream().anyMatch(l -> l.contains("Reconnect to use newly enabled providers")), provider.toString());
    }

    private List<String> outcomeLines(CompanionConfig from, CompanionConfig to) {
        try {
            Files.writeString(file(), from.toJson());
            LiveConfig live = live(ConfigFile.FILES);
            List<String> lines = new ArrayList<>();
            for (ConfigKey key : ConfigKey.values()) {
                if (!key.get(from).equals(key.get(to))) {
                    lines.addAll(live.set(STEVE, key.key(), String.valueOf(key.get(to))).lines());
                }
            }
            return lines;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void writerEscapesAndKeepsEmptyContainers() {
        Map<String, Object> tree = new LinkedHashMap<>();
        tree.put("text", "a\"b\\c\nd\u0001");
        tree.put("empty", new LinkedHashMap<>());
        tree.put("list", List.of());
        tree.put("nothing", null);
        tree.put("whole", 4.0);
        String json = ConfigFile.toJson(tree);
        assertEquals("""
                {
                  "text": "a\\"b\\\\c\\nd\\u0001",
                  "empty": {},
                  "list": [],
                  "nothing": null,
                  "whole": 4
                }
                """, json);
        assertEquals(tree.get("text"), ((Map<?, ?>) TestJson.parse(json)).get("text"));
        assertNull(((Map<?, ?>) TestJson.parse(json)).get("nothing"));
    }

    /** File operations whose steps can be made to fail. */
    private static final class FailingIo implements ConfigFile.Io {
        boolean failMove;
        /** Moves that succeed before every later one fails. */
        int failMoveAfter = Integer.MAX_VALUE;

        @Override
        public String read(Path file) throws IOException {
            return ConfigFile.FILES.read(file);
        }

        @Override
        public void writeSynced(Path file, String text) throws IOException {
            ConfigFile.FILES.writeSynced(file, text);
        }

        @Override
        public void copy(Path from, Path to) throws IOException {
            ConfigFile.FILES.copy(from, to);
        }

        @Override
        public void move(Path from, Path to) throws IOException {
            if (failMove || failMoveAfter-- <= 0) {
                throw new IOException("disk full (injected)");
            }
            ConfigFile.FILES.move(from, to);
        }

        @Override
        public void deleteIfExists(Path file) throws IOException {
            ConfigFile.FILES.deleteIfExists(file);
        }

        @Override
        public boolean exists(Path file) {
            return ConfigFile.FILES.exists(file);
        }
    }

    /**
     * A minimal JSON parser standing in for the platforms' Gson in this plain-Java library: ordered objects, numbers
     * keeping their text (like Gson's {@code LAZILY_PARSED_NUMBER}).
     */
    static final class TestJson {
        /** A number that remembers how it was written. */
        static final class Text extends Number {
            private static final long serialVersionUID = 1L;
            private final String text;

            Text(String text) {
                this.text = text;
            }

            @Override
            public int intValue() {
                return (int) doubleValue();
            }

            @Override
            public long longValue() {
                return (long) doubleValue();
            }

            @Override
            public float floatValue() {
                return (float) doubleValue();
            }

            @Override
            public double doubleValue() {
                return Double.parseDouble(text);
            }

            @Override
            public String toString() {
                return text;
            }
        }

        private final String s;
        private int i;

        private TestJson(String s) {
            this.s = s;
        }

        static Object parse(String text) {
            TestJson p = new TestJson(text);
            Object value = p.value();
            p.space();
            if (p.i != text.length()) {
                throw new IllegalArgumentException("trailing data at " + p.i);
            }
            return value;
        }

        private void space() {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) {
                i++;
            }
        }

        private char next() {
            space();
            if (i >= s.length()) {
                throw new IllegalArgumentException("end of input");
            }
            return s.charAt(i);
        }

        private void expect(char c) {
            if (next() != c) {
                throw new IllegalArgumentException("expected " + c + " at " + i);
            }
            i++;
        }

        private Object value() {
            char c = next();
            switch (c) {
                case '{' -> {
                    i++;
                    Map<String, Object> map = new LinkedHashMap<>();
                    if (next() == '}') {
                        i++;
                        return map;
                    }
                    while (true) {
                        String key = string();
                        expect(':');
                        map.put(key, value());
                        if (next() == ',') {
                            i++;
                        } else {
                            expect('}');
                            return map;
                        }
                    }
                }
                case '[' -> {
                    i++;
                    List<Object> list = new ArrayList<>();
                    if (next() == ']') {
                        i++;
                        return list;
                    }
                    while (true) {
                        list.add(value());
                        if (next() == ',') {
                            i++;
                        } else {
                            expect(']');
                            return list;
                        }
                    }
                }
                case '"' -> {
                    return string();
                }
                default -> {
                    for (String word : List.of("true", "false", "null")) {
                        if (s.startsWith(word, i)) {
                            i += word.length();
                            return word.equals("null") ? null : Boolean.valueOf(word);
                        }
                    }
                    int start = i;
                    while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) {
                        i++;
                    }
                    if (start == i) {
                        throw new IllegalArgumentException("unexpected " + c + " at " + i);
                    }
                    return new Text(s.substring(start, i));
                }
            }
        }

        private String string() {
            expect('"');
            StringBuilder b = new StringBuilder();
            while (true) {
                char c = s.charAt(i++);
                if (c == '"') {
                    return b.toString();
                }
                if (c == '\\') {
                    char e = s.charAt(i++);
                    switch (e) {
                        case 'n' -> b.append('\n');
                        case 't' -> b.append('\t');
                        case 'r' -> b.append('\r');
                        case 'b' -> b.append('\b');
                        case 'f' -> b.append('\f');
                        case 'u' -> {
                            b.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                            i += 4;
                        }
                        default -> b.append(e);
                    }
                } else {
                    b.append(c);
                }
            }
        }
    }
}
