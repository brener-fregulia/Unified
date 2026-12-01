package unified.settings

import com.google.gson.JsonParser
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import unified.settings.config.OpeningBehavior
import unified.settings.config.WorkspacePreferences
import unified.settings.ui.WorkspaceKeys

/** The library's own preferences file (unified-settings-integration.md §22.3) and its translation keys. */
class WorkspacePreferencesTest {
    @TempDir
    lateinit var dir: Path

    private fun file(): Path = dir.resolve("unified_settings").resolve("config.json")

    private fun write(text: String) {
        Files.createDirectories(file().parent)
        Files.writeString(file(), text)
    }

    @Test
    fun aMissingFileGivesHomeAndIsNotCreatedByLoading() {
        val prefs = WorkspacePreferences(file())
        assertEquals(OpeningBehavior.HOME, prefs.openingBehavior)
        assertNull(prefs.openingSelection())
        assertFalse(Files.exists(file()), "loading writes nothing")
    }

    @Test
    fun choicesPersistAcrossSessionsByStableIds() {
        val prefs = WorkspacePreferences(file())
        prefs.rememberFeature("qol_unified", "sound_control")
        assertNull(prefs.openingSelection(), "Home mode ignores the remembered feature")
        prefs.setOpeningBehavior(OpeningBehavior.LAST_FEATURE)
        val next = WorkspacePreferences(file())
        assertEquals(OpeningBehavior.LAST_FEATURE, next.openingBehavior)
        assertEquals("qol_unified" to "sound_control", next.openingSelection())
        val json = JsonParser.parseString(Files.readString(file())).asJsonObject
        assertEquals(1, json.get("schemaVersion").asInt)
        assertEquals("last_feature", json.get("opening_behavior").asString)
        assertEquals(setOf("schemaVersion", "opening_behavior", "last_module", "last_feature"), json.keySet(),
            "only shared UI preferences, no module settings")
    }

    @Test
    fun anUnchangedSelectionIsNotRewritten() {
        val prefs = WorkspacePreferences(file())
        prefs.rememberFeature("qol_unified", "food_hud")
        val before = Files.getLastModifiedTime(file())
        Files.setLastModifiedTime(file(), java.nio.file.attribute.FileTime.fromMillis(0))
        prefs.rememberFeature("qol_unified", "food_hud")
        assertEquals(0, Files.getLastModifiedTime(file()).toMillis(), "no write for the same feature")
        assertTrue(before.toMillis() > 0)
    }

    @Test
    fun invalidFieldsFallBackOneByOneAndUnknownKeysAreKept() {
        write("""{"schemaVersion":1,"opening_behavior":"sideways","last_module":"qol_unified","extra":{"a":1}}""")
        val prefs = WorkspacePreferences(file())
        assertEquals(OpeningBehavior.HOME, prefs.openingBehavior, "unknown value")
        assertNull(prefs.lastModule, "a module without a feature is no selection")
        prefs.rememberFeature("unified_optimizations", "fast_quit")
        val json = JsonParser.parseString(Files.readString(file())).asJsonObject
        assertTrue(json.has("extra"), "unknown keys survive a write")
        write("""{"opening_behavior":"last_feature","last_module":"Not An Id!","last_feature":"x"}""")
        assertNull(WorkspacePreferences(file()).openingSelection(), "malformed ids are ignored")
    }

    @Test
    fun aBrokenFileGivesDefaultsAndIsSetAsideOnTheFirstWrite() {
        write("{ not json")
        val prefs = WorkspacePreferences(file())
        assertEquals(WorkspacePreferences.LoadStatus.INVALID, prefs.status)
        assertEquals(OpeningBehavior.HOME, prefs.openingBehavior)
        prefs.setOpeningBehavior(OpeningBehavior.LAST_FEATURE)
        assertTrue(Files.exists(file().resolveSibling("config.json.invalid")))
        assertEquals(OpeningBehavior.LAST_FEATURE, WorkspacePreferences(file()).openingBehavior)
    }

    @Test
    fun aNewerFileIsReadButNeverOverwritten() {
        val text = """{"schemaVersion":99,"opening_behavior":"last_feature","last_module":"a","last_feature":"b"}"""
        write(text)
        val prefs = WorkspacePreferences(file())
        assertEquals("a" to "b", prefs.openingSelection())
        assertThrows(java.io.IOException::class.java) { prefs.setOpeningBehavior(OpeningBehavior.HOME) }
        assertEquals(OpeningBehavior.LAST_FEATURE, prefs.openingBehavior, "a failed save changes nothing")
        assertEquals(text, Files.readString(file()))
    }

    @Test
    fun everyWorkspaceKeyIsTranslatedInEnglishAndPortuguese() {
        val keys = WorkspaceKeys::class.java.declaredFields
            .filter { it.type == String::class.java && java.lang.reflect.Modifier.isStatic(it.modifiers) }
            .map { it.get(null) as String }
        assertTrue(keys.contains(WorkspaceKeys.OPENING_LAST))
        for (lang in listOf("en_us", "pt_br")) {
            val stream = javaClass.getResourceAsStream("/assets/unified_settings/lang/$lang.json")!!
            val json = JsonParser.parseString(stream.readAllBytes().toString(Charsets.UTF_8)).asJsonObject
            for (key in keys) assertTrue(json.has(key), "$lang lacks $key")
        }
    }

    @Test
    fun experimentalFeaturesDefaultOffAndPersistWithUnknownKeys() {
        write("""{"schemaVersion":1,"opening_behavior":"last_feature","future_key":{"a":1}}""")
        val prefs = WorkspacePreferences(file())
        assertFalse(prefs.experimentalFeaturesEnabled, "missing key: OFF")
        prefs.setExperimentalFeaturesEnabled(true)
        val next = WorkspacePreferences(file())
        assertTrue(next.experimentalFeaturesEnabled)
        assertEquals(OpeningBehavior.LAST_FEATURE, next.openingBehavior, "other preferences unchanged")
        val json = JsonParser.parseString(Files.readString(file())).asJsonObject
        assertTrue(json.get("experimental_features_enabled").asBoolean)
        assertEquals(1, json.getAsJsonObject("future_key").get("a").asInt, "unknown keys kept")
        assertTrue(Files.list(file().parent).noneMatch { it.fileName.toString().endsWith(".tmp") }, "atomic write")
    }

    @Test
    fun onlyTheBooleanTrueEnablesExperimentalFeatures() {
        for (value in listOf("\"true\"", "1", "null", "{}")) {
            write("""{"schemaVersion":1,"experimental_features_enabled":$value}""")
            assertFalse(WorkspacePreferences(file()).experimentalFeaturesEnabled, value)
        }
    }

    @Test
    fun aNewerFileIsNeverOverwrittenByTheGate() {
        write("""{"schemaVersion":99,"experimental_features_enabled":false}""")
        val prefs = WorkspacePreferences(file())
        assertThrows(java.io.IOException::class.java) { prefs.setExperimentalFeaturesEnabled(true) }
        assertFalse(prefs.experimentalFeaturesEnabled)
        assertTrue(Files.readString(file()).contains("99"))
    }

    @Test
    fun experimentalKeysExistInBothLanguages() {
        for (lang in listOf("en_us", "pt_br")) {
            val json = JsonParser.parseString(javaClass.getResource("/assets/unified_settings/lang/$lang.json")!!
                .readText()).asJsonObject
            for (key in listOf(WorkspaceKeys.EXPERIMENTAL, WorkspaceKeys.EXPERIMENTAL_HINT,
                    WorkspaceKeys.EXPERIMENTAL_NO, WorkspaceKeys.EXPERIMENTAL_YES, WorkspaceKeys.NAV_EXPERIMENTAL)) {
                assertTrue(json.has(key), "$lang: $key")
            }
        }
    }
}
