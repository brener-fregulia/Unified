package unified.settings.platform.demo

import com.google.gson.JsonParser
import java.nio.file.Files
import net.minecraft.client.gui.screens.Screen
import unified.settings.api.UnifiedSettingsProvider
import unified.settings.config.WorkspacePreferences
import unified.settings.registry.ProviderRegistry

/** The spike's own provider, declared in neoforge.mods.toml (`[modproperties.unified_mlspike]`). */
class SpikeSettingsProvider : UnifiedSettingsProvider {
    override val moduleId: String = "unified_mlspike"
    override val nameKey: String = "unified_mlspike.name"
    override val order: Int = 99
    override fun openSettings(parent: Screen?): Screen? = null
}

/**
 * MDA1b: exercises the production Settings code through the two seams on a real loader. Provider discovery and the
 * preferences file are read through [unified.settings.platform.SettingsPlatform]; one remembered feature is written
 * to prove that existing values and unknown keys survive. Returns report lines; never opens a screen.
 */
object SettingsSeamDemo {
    @JvmStatic
    fun run(): Map<String, String> {
        val out = linkedMapOf<String, String>()
        val modules = ProviderRegistry.modules()
        out["settings.providers"] = modules.joinToString(",") { "${it.modId}:${if (it.available) "ok" else "failed"}" }
        val prefs = WorkspacePreferences.shared()
        out["settings.prefs.status"] = prefs.status.name
        out["settings.prefs.opening_behavior"] = prefs.openingBehavior.id
        out["settings.prefs.last"] = "${prefs.lastModule}/${prefs.lastFeature}"
        out["settings.prefs.experimental"] = prefs.experimentalFeaturesEnabled.toString()
        val file = Files.list(Files.createDirectories(
            unified.settings.platform.SettingsPlatform.current().configDir().resolve("unified_settings"))).use { s ->
            s.filter { it.fileName.toString() == "config.json" }.findFirst().orElse(null)
        }
        out["settings.prefs.file"] = file?.let { "config/unified_settings/${it.fileName}" } ?: "<none>"
        prefs.rememberFeature("unified_mlspike", "seam_demo")
        if (file != null) {
            val json = JsonParser.parseString(Files.readString(file)).asJsonObject
            out["settings.prefs.after_write"] = json.keySet().sorted().joinToString(",") { "$it=${json[it]}" }
        }
        return out
    }
}
