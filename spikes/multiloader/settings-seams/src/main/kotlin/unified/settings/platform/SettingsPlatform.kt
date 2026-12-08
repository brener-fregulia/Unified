package unified.settings.platform

import java.nio.file.Path
import unified.settings.registry.ProviderRegistry

/**
 * MDA1b prototype: the only two things Unified Settings' loader-free code needs from a loader. Installed once by the
 * loader adapter during its client initialization, before the workspace can open.
 */
interface SettingsPlatform {
    /** The loader's configuration directory; Settings keeps using `<configDir>/unified_settings/config.json`. */
    fun configDir(): Path

    /** Every installed mod that declares a Unified Settings provider, with a way to create it. */
    fun providerCandidates(): List<ProviderRegistry.Candidate>

    companion object {
        @Volatile
        private var installed: SettingsPlatform? = null

        @JvmStatic
        fun install(platform: SettingsPlatform) {
            installed = platform
        }

        @JvmStatic
        fun current(): SettingsPlatform = installed ?: error("Unified Settings: no loader platform installed")
    }
}
