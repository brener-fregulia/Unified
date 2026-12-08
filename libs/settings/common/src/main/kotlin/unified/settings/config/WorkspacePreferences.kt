package unified.settings.config

import com.google.gson.GsonBuilder
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import org.slf4j.LoggerFactory
import unified.settings.platform.SettingsPlatform

/** What the workspace shows when it opens without a contextual feature (unified-settings-integration.md §22). */
enum class OpeningBehavior(val id: String) {
    HOME("home"),
    LAST_FEATURE("last_feature");

    companion object {
        /** The value stored as [id], or null for anything else. */
        @JvmStatic
        fun fromId(id: String?): OpeningBehavior? = entries.firstOrNull { it.id == id }
    }
}

/**
 * The shared workspace's own preferences, in `config/unified_settings/config.json` (§22.3): the opening behavior and
 * the last selected feature, by stable module and feature ids. Module settings never go here.
 *
 * Loading never fails: a missing file, a broken file or an invalid field gives the default for that field. Writes are
 * atomic and keep unknown keys. A file from a newer schema is read where it can be but never overwritten. An invalid
 * file is renamed to `config.json.invalid` before the first write replaces it.
 */
class WorkspacePreferences(private val file: Path) {

    enum class LoadStatus { MISSING, LOADED, INVALID, NEWER }

    var status: LoadStatus = LoadStatus.MISSING
        private set

    var openingBehavior: OpeningBehavior = OpeningBehavior.HOME
        private set

    var lastModule: String? = null
        private set

    var lastFeature: String? = null
        private set

    /** The global experimental gate (§23); false unless the file holds the boolean `true`. */
    var experimentalFeaturesEnabled: Boolean = false
        private set

    private var root = JsonObject()

    init {
        load()
    }

    private fun load() {
        if (!Files.exists(file)) return
        val parsed = try {
            JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8))
        } catch (e: Exception) {
            LOGGER.warn("Unified Settings: {} is not valid JSON; using defaults", file, e)
            status = LoadStatus.INVALID
            return
        }
        if (!parsed.isJsonObject) {
            status = LoadStatus.INVALID
            return
        }
        root = parsed.asJsonObject
        val schema = int(root.get(SCHEMA))
        status = if (schema != null && schema > SCHEMA_VERSION) LoadStatus.NEWER else LoadStatus.LOADED
        openingBehavior = OpeningBehavior.fromId(string(root.get(OPENING))) ?: OpeningBehavior.HOME
        experimentalFeaturesEnabled = root.get(EXPERIMENTAL)
            ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }?.asBoolean ?: false
        val module = string(root.get(LAST_MODULE))?.takeIf(::validId)
        val feature = string(root.get(LAST_FEATURE))?.takeIf(::validId)
        // Only a complete pair is a selection: a feature id alone could name a feature of another module.
        if (module != null && feature != null) {
            lastModule = module
            lastFeature = feature
        }
    }

    /** The feature to open for [openingBehavior], as (module id, feature id), or null for Home. */
    fun openingSelection(): Pair<String, String>? {
        if (openingBehavior != OpeningBehavior.LAST_FEATURE) return null
        val module = lastModule ?: return null
        val feature = lastFeature ?: return null
        return module to feature
    }

    /**
     * Stores [behavior] and writes the file; nothing changes when the write fails.
     *
     * @throws IOException when the file cannot be written (including a file from a newer schema)
     */
    fun setOpeningBehavior(behavior: OpeningBehavior) {
        if (behavior == openingBehavior && status != LoadStatus.MISSING) return
        write { it.addProperty(OPENING, behavior.id) }
        openingBehavior = behavior
    }

    /**
     * Stores the experimental gate and writes the file; nothing changes when the write fails.
     *
     * @throws IOException when the file cannot be written (including a file from a newer schema)
     */
    fun setExperimentalFeaturesEnabled(enabled: Boolean) {
        if (enabled == experimentalFeaturesEnabled && status != LoadStatus.MISSING) return
        write { it.addProperty(EXPERIMENTAL, enabled) }
        experimentalFeaturesEnabled = enabled
    }

    /**
     * Remembers the selected feature; writes only when it changed.
     *
     * @throws IOException when the file cannot be written; the remembered value is then unchanged
     */
    fun rememberFeature(moduleId: String, featureId: String) {
        if (!validId(moduleId) || !validId(featureId)) return
        if (moduleId == lastModule && featureId == lastFeature) return
        write {
            it.addProperty(LAST_MODULE, moduleId)
            it.addProperty(LAST_FEATURE, featureId)
        }
        lastModule = moduleId
        lastFeature = featureId
    }

    private fun write(change: (JsonObject) -> Unit) {
        if (status == LoadStatus.NEWER) {
            throw IOException("config.json was written by a newer version; not overwritten")
        }
        if (status == LoadStatus.INVALID && Files.exists(file)) {
            Files.move(file, file.resolveSibling("config.json.invalid"), StandardCopyOption.REPLACE_EXISTING)
            root = JsonObject()
        }
        val next = root.deepCopy()
        next.addProperty(SCHEMA, SCHEMA_VERSION)
        if (!next.has(OPENING)) next.addProperty(OPENING, openingBehavior.id)
        change(next)
        Files.createDirectories(file.parent)
        val temp = Files.createTempFile(file.parent, "config", ".json.tmp")
        try {
            Files.writeString(temp, GSON.toJson(next) + "\n", StandardCharsets.UTF_8)
            try {
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (e: AtomicMoveNotSupportedException) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temp)
        }
        root = next
        status = LoadStatus.LOADED
    }

    companion object {
        const val SCHEMA_VERSION: Int = 1
        private const val SCHEMA = "schemaVersion"
        private const val OPENING = "opening_behavior"
        private const val LAST_MODULE = "last_module"
        private const val LAST_FEATURE = "last_feature"
        private const val EXPERIMENTAL = "experimental_features_enabled"
        private val ID = Regex("^[a-z0-9][a-z0-9_.-]{0,63}$")
        private val GSON = GsonBuilder().setPrettyPrinting().create()
        private val LOGGER = LoggerFactory.getLogger("unified_settings")

        @Volatile
        private var shared: WorkspacePreferences? = null

        /**
         * The game's preferences, loaded on first use: when the workspace first opens, or at startup when a module
         * with an experimental feature reads [ExperimentalFeatures.enabled][unified.settings.api.ExperimentalFeatures].
         */
        @JvmStatic
        fun shared(): WorkspacePreferences = shared ?: synchronized(this) {
            shared ?: WorkspacePreferences(
                SettingsPlatform.current().configDir().resolve("unified_settings").resolve("config.json"))
                .also { shared = it }
        }

        /** Reads the file again on next use; for development game tests that replace the file. */
        @JvmStatic
        fun reload() {
            shared = null
        }

        private fun validId(id: String): Boolean = ID.matches(id)

        private fun string(e: JsonElement?): String? =
            e?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString

        private fun int(e: JsonElement?): Int? =
            e?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asNumber?.toInt()
    }
}
