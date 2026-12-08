package unified.settings.platform

import java.nio.file.Path
import net.fabricmc.loader.api.FabricLoader
import unified.settings.api.UnifiedSettingsProvider
import unified.settings.registry.ProviderRegistry

/**
 * Fabric's [SettingsPlatform]: Fabric Loader's configuration directory, and providers from the `unified-settings`
 * entrypoint each Unified mod declares in its `fabric.mod.json` (unchanged since library 1.0).
 */
class LoaderSettingsPlatform : SettingsPlatform {
    override fun configDir(): Path = FabricLoader.getInstance().configDir

    override fun providerCandidates(): List<ProviderRegistry.Candidate> = FabricLoader.getInstance()
        .getEntrypointContainers(UnifiedSettingsProvider.ENTRYPOINT, UnifiedSettingsProvider::class.java)
        .map { container -> ProviderRegistry.Candidate(container.provider.metadata.id) { container.entrypoint } }
}
