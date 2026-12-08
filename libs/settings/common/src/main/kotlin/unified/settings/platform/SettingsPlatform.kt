package unified.settings.platform

import java.nio.file.Path
import unified.settings.registry.ProviderRegistry

/**
 * What the loader-independent Settings code needs from a mod loader (multi-loader architecture, MDA1c): the
 * configuration directory and the installed providers. Each loader adapter ships exactly one implementation, always
 * named [IMPLEMENTATION], with a public no-argument constructor.
 *
 * Resolved lazily on first use, from whichever thread asks first, so it never depends on the order in which mods are
 * constructed: NeoForge constructs mods on parallel worker threads and another Unified mod may read
 * [ExperimentalFeatures][unified.settings.api.ExperimentalFeatures] before the Settings adapter's own entry point
 * has run. The JVM's class initialization makes the lookup happen once and safely.
 */
interface SettingsPlatform {
    /** The loader's configuration directory; Settings keeps its file at `<configDir>/unified_settings/config.json`. */
    fun configDir(): Path

    /** Every installed mod that declares a Unified Settings provider, with a way to create it; read once. */
    fun providerCandidates(): List<ProviderRegistry.Candidate>

    companion object {
        /** The one class each loader adapter provides (Fabric and NeoForge JARs each contain their own). */
        const val IMPLEMENTATION: String = "unified.settings.platform.LoaderSettingsPlatform"

        /** The current loader's platform. */
        @JvmStatic
        fun current(): SettingsPlatform = PlatformHolder.platform
    }
}

private object PlatformHolder {
    val platform: SettingsPlatform = Class.forName(SettingsPlatform.IMPLEMENTATION, true,
        SettingsPlatform::class.java.classLoader).getDeclaredConstructor().newInstance() as SettingsPlatform
}
