package unified.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import unified.settings.config.OpeningBehavior;
import unified.settings.config.WorkspacePreferences;
import unified.settings.config.WorkspacePreferences.Selection;
import unified.settings.ui.WorkspaceKeys;

/** The library's own preferences file (unified-settings-integration.md §22.3) and its translation keys. */
class WorkspacePreferencesTest {
    @TempDir
    Path dir;

    private Path file() {
        return dir.resolve("unified_settings").resolve("config.json");
    }

    private void write(String text) throws IOException {
        Files.createDirectories(file().getParent());
        Files.writeString(file(), text);
    }

    private JsonObject json() throws IOException {
        return JsonParser.parseString(Files.readString(file())).getAsJsonObject();
    }

    private static JsonObject lang(String lang) throws IOException {
        try (InputStream stream = WorkspacePreferencesTest.class
                .getResourceAsStream("/assets/unified_settings/lang/" + lang + ".json")) {
            assertNotNull(stream, lang);
            return JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void aMissingFileGivesHomeAndIsNotCreatedByLoading() {
        WorkspacePreferences prefs = new WorkspacePreferences(file());
        assertEquals(OpeningBehavior.HOME, prefs.getOpeningBehavior());
        assertNull(prefs.openingSelection());
        assertFalse(Files.exists(file()), "loading writes nothing");
    }

    @Test
    void choicesPersistAcrossSessionsByStableIds() throws IOException {
        WorkspacePreferences prefs = new WorkspacePreferences(file());
        prefs.rememberFeature("qol_unified", "sound_control");
        assertNull(prefs.openingSelection(), "Home mode ignores the remembered feature");
        prefs.setOpeningBehavior(OpeningBehavior.LAST_FEATURE);
        WorkspacePreferences next = new WorkspacePreferences(file());
        assertEquals(OpeningBehavior.LAST_FEATURE, next.getOpeningBehavior());
        assertEquals(new Selection("qol_unified", "sound_control"), next.openingSelection());
        JsonObject json = json();
        assertEquals(1, json.get("schemaVersion").getAsInt());
        assertEquals("last_feature", json.get("opening_behavior").getAsString());
        assertEquals(Set.of("schemaVersion", "opening_behavior", "last_module", "last_feature"), json.keySet(),
                "only shared UI preferences, no module settings");
    }

    @Test
    void anUnchangedSelectionIsNotRewritten() throws IOException {
        WorkspacePreferences prefs = new WorkspacePreferences(file());
        prefs.rememberFeature("qol_unified", "food_hud");
        FileTime before = Files.getLastModifiedTime(file());
        Files.setLastModifiedTime(file(), FileTime.fromMillis(0));
        prefs.rememberFeature("qol_unified", "food_hud");
        assertEquals(0, Files.getLastModifiedTime(file()).toMillis(), "no write for the same feature");
        assertTrue(before.toMillis() > 0);
    }

    @Test
    void invalidFieldsFallBackOneByOneAndUnknownKeysAreKept() throws IOException {
        write("{\"schemaVersion\":1,\"opening_behavior\":\"sideways\",\"last_module\":\"qol_unified\","
                + "\"extra\":{\"a\":1}}");
        WorkspacePreferences prefs = new WorkspacePreferences(file());
        assertEquals(OpeningBehavior.HOME, prefs.getOpeningBehavior(), "unknown value");
        assertNull(prefs.getLastModule(), "a module without a feature is no selection");
        prefs.rememberFeature("unified_optimizations", "fast_quit");
        assertTrue(json().has("extra"), "unknown keys survive a write");
        write("{\"opening_behavior\":\"last_feature\",\"last_module\":\"Not An Id!\",\"last_feature\":\"x\"}");
        assertNull(new WorkspacePreferences(file()).openingSelection(), "malformed ids are ignored");
    }

    @Test
    void aBrokenFileGivesDefaultsAndIsSetAsideOnTheFirstWrite() throws IOException {
        write("{ not json");
        WorkspacePreferences prefs = new WorkspacePreferences(file());
        assertEquals(WorkspacePreferences.LoadStatus.INVALID, prefs.getStatus());
        assertEquals(OpeningBehavior.HOME, prefs.getOpeningBehavior());
        prefs.setOpeningBehavior(OpeningBehavior.LAST_FEATURE);
        assertTrue(Files.exists(file().resolveSibling("config.json.invalid")));
        assertEquals(OpeningBehavior.LAST_FEATURE, new WorkspacePreferences(file()).getOpeningBehavior());
    }

    @Test
    void aNewerFileIsReadButNeverOverwritten() throws IOException {
        String text = "{\"schemaVersion\":99,\"opening_behavior\":\"last_feature\",\"last_module\":\"a\","
                + "\"last_feature\":\"b\"}";
        write(text);
        WorkspacePreferences prefs = new WorkspacePreferences(file());
        assertEquals(new Selection("a", "b"), prefs.openingSelection());
        assertThrows(IOException.class, () -> prefs.setOpeningBehavior(OpeningBehavior.HOME));
        assertEquals(OpeningBehavior.LAST_FEATURE, prefs.getOpeningBehavior(), "a failed save changes nothing");
        assertEquals(text, Files.readString(file()));
    }

    @Test
    void everyWorkspaceKeyIsTranslatedInEnglishAndPortuguese() throws IOException, IllegalAccessException {
        List<String> keys = new ArrayList<>();
        for (Field field : WorkspaceKeys.class.getDeclaredFields()) {
            if (field.getType() == String.class && Modifier.isStatic(field.getModifiers())) {
                keys.add((String) field.get(null));
            }
        }
        assertTrue(keys.contains(WorkspaceKeys.OPENING_LAST));
        for (String lang : List.of("en_us", "pt_br")) {
            JsonObject json = lang(lang);
            for (String key : keys) {
                assertTrue(json.has(key), lang + " lacks " + key);
            }
        }
    }

    @Test
    void experimentalFeaturesDefaultOffAndPersistWithUnknownKeys() throws IOException {
        write("{\"schemaVersion\":1,\"opening_behavior\":\"last_feature\",\"future_key\":{\"a\":1}}");
        WorkspacePreferences prefs = new WorkspacePreferences(file());
        assertFalse(prefs.isExperimentalFeaturesEnabled(), "missing key: OFF");
        prefs.setExperimentalFeaturesEnabled(true);
        WorkspacePreferences next = new WorkspacePreferences(file());
        assertTrue(next.isExperimentalFeaturesEnabled());
        assertEquals(OpeningBehavior.LAST_FEATURE, next.getOpeningBehavior(), "other preferences unchanged");
        JsonObject json = json();
        assertTrue(json.get("experimental_features_enabled").getAsBoolean());
        assertEquals(1, json.getAsJsonObject("future_key").get("a").getAsInt(), "unknown keys kept");
        try (Stream<Path> files = Files.list(file().getParent())) {
            assertTrue(files.noneMatch(p -> p.getFileName().toString().endsWith(".tmp")), "atomic write");
        }
    }

    @Test
    void onlyTheBooleanTrueEnablesExperimentalFeatures() throws IOException {
        for (String value : List.of("\"true\"", "1", "null", "{}")) {
            write("{\"schemaVersion\":1,\"experimental_features_enabled\":" + value + "}");
            assertFalse(new WorkspacePreferences(file()).isExperimentalFeaturesEnabled(), value);
        }
    }

    @Test
    void aNewerFileIsNeverOverwrittenByTheGate() throws IOException {
        write("{\"schemaVersion\":99,\"experimental_features_enabled\":false}");
        WorkspacePreferences prefs = new WorkspacePreferences(file());
        assertThrows(IOException.class, () -> prefs.setExperimentalFeaturesEnabled(true));
        assertFalse(prefs.isExperimentalFeaturesEnabled());
        assertTrue(Files.readString(file()).contains("99"));
    }

    @Test
    void experimentalKeysExistInBothLanguages() throws IOException {
        for (String lang : List.of("en_us", "pt_br")) {
            JsonObject json = lang(lang);
            for (String key : List.of(WorkspaceKeys.EXPERIMENTAL, WorkspaceKeys.EXPERIMENTAL_HINT,
                    WorkspaceKeys.EXPERIMENTAL_NO, WorkspaceKeys.EXPERIMENTAL_YES, WorkspaceKeys.NAV_EXPERIMENTAL)) {
                assertTrue(json.has(key), lang + ": " + key);
            }
        }
    }

    // ---- R2.3: compatibility with files the Kotlin implementation wrote ----

    /**
     * A file exactly as the Kotlin implementation (before R2.3) wrote it, with non-default choices and an unknown key:
     * read as before, and a write keeps every other byte of meaning (values, unknown key, pretty form).
     */
    @Test
    void aFileWrittenBeforeR23IsReadAndKeptOnWrite() throws IOException {
        String kotlinWritten = """
                {
                  "schemaVersion": 1,
                  "opening_behavior": "last_feature",
                  "last_module": "qol_unified",
                  "last_feature": "zoom",
                  "experimental_features_enabled": true,
                  "x_future_key": "kept"
                }
                """;
        write(kotlinWritten);
        WorkspacePreferences prefs = new WorkspacePreferences(file());
        assertEquals(WorkspacePreferences.LoadStatus.LOADED, prefs.getStatus());
        assertEquals(new Selection("qol_unified", "zoom"), prefs.openingSelection());
        assertTrue(prefs.isExperimentalFeaturesEnabled());
        prefs.rememberFeature("unified_optimizations", "fast_quit");
        String after = Files.readString(file());
        assertEquals(kotlinWritten.replace("qol_unified", "unified_optimizations").replace("\"zoom\"", "\"fast_quit\""),
                after, "same layout, key order and unknown key; only the remembered feature changed");
    }

    /** Pretty-printed with a trailing newline and schema first, as the Kotlin implementation wrote a new file. */
    @Test
    void aNewFileHasTheFormerLayout() throws IOException {
        new WorkspacePreferences(file()).setOpeningBehavior(OpeningBehavior.HOME);
        assertEquals("{\n  \"schemaVersion\": 1,\n  \"opening_behavior\": \"home\"\n}\n", Files.readString(file()));
    }

    @Test
    void openingBehaviorIdsAreStable() {
        assertEquals("home", OpeningBehavior.HOME.id());
        assertEquals("last_feature", OpeningBehavior.LAST_FEATURE.id());
        assertEquals(OpeningBehavior.LAST_FEATURE, OpeningBehavior.fromId("last_feature"));
        assertNull(OpeningBehavior.fromId(null));
        assertNull(OpeningBehavior.fromId("LAST_FEATURE"));
    }
}
