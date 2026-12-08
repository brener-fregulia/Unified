package unified.mlspike.neoforge;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforgespi.language.IModInfo;
import unified.settings.api.UnifiedSettingsProvider;
import unified.settings.platform.SettingsPlatform;
import unified.settings.registry.ProviderRegistry;

/**
 * MDA1b prototype of Unified Settings' NeoForge seams. NeoForge has no entrypoints, so a mod declares its provider
 * class in neoforge.mods.toml: {@code [modproperties.<modid>] unified_settings_provider = "<class>"} (metadata only,
 * no class scanning, like Fabric's "unified-settings" entrypoint). A Kotlin object provider is read from INSTANCE.
 */
final class NeoForgeSettingsPlatform implements SettingsPlatform {
    static final String PROPERTY = "unified_settings_provider";

    @Override
    public Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public List<ProviderRegistry.Candidate> providerCandidates() {
        List<ProviderRegistry.Candidate> candidates = new ArrayList<>();
        for (IModInfo mod : ModList.get().getMods()) {
            if (mod.getModProperties().get(PROPERTY) instanceof String className) {
                candidates.add(new ProviderRegistry.Candidate(mod.getModId(), () -> create(className)));
            }
        }
        return candidates;
    }

    private static UnifiedSettingsProvider create(String className) {
        try {
            Class<?> type = Class.forName(className, true, NeoForgeSettingsPlatform.class.getClassLoader());
            try {
                Field instance = type.getField("INSTANCE");
                return (UnifiedSettingsProvider) instance.get(null);
            } catch (NoSuchFieldException e) {
                return (UnifiedSettingsProvider) type.getDeclaredConstructor().newInstance();
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot create Unified Settings provider " + className, e);
        }
    }
}
