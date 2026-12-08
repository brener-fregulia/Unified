package unified.settings.platform;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import kotlin.jvm.functions.Function0;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforgespi.language.IModInfo;
import unified.settings.api.UnifiedSettingsProvider;
import unified.settings.registry.ProviderRegistry;

/**
 * NeoForge's {@link SettingsPlatform}. NeoForge has no entrypoints, so a mod declares its provider classes in its own
 * {@code neoforge.mods.toml} (metadata only, no class scanning; Q-MDA19):
 *
 * <pre>
 * [modproperties.&lt;modid&gt;]
 * unified_settings_provider = "com.example.ExampleSettingsProvider"   # or a list of class names
 * </pre>
 *
 * A Kotlin {@code object} provider is read from its {@code INSTANCE} field; any other class needs a public no-argument
 * constructor, as for a Fabric entrypoint. Creation happens when the registry resolves the candidate, so a provider
 * that fails is isolated with its mod id.
 */
public final class LoaderSettingsPlatform implements SettingsPlatform {
    /** The {@code modproperties} key a mod uses to declare its Unified Settings providers. */
    public static final String PROPERTY = "unified_settings_provider";

    @Override
    public Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public List<ProviderRegistry.Candidate> providerCandidates() {
        List<ProviderRegistry.Candidate> candidates = new ArrayList<>();
        for (IModInfo mod : ModList.get().getMods()) {
            for (String className : classNames(mod.getModProperties().get(PROPERTY))) {
                Function0<UnifiedSettingsProvider> create = () -> create(className);
                candidates.add(new ProviderRegistry.Candidate(mod.getModId(), create));
            }
        }
        return candidates;
    }

    private static List<String> classNames(Object value) {
        if (value instanceof String name) {
            return List.of(name);
        }
        List<String> names = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof String name) {
                    names.add(name);
                }
            }
        }
        return names;
    }

    private static UnifiedSettingsProvider create(String className) {
        try {
            Class<?> type = Class.forName(className, true, LoaderSettingsPlatform.class.getClassLoader());
            Object provider;
            try {
                Field instance = type.getField("INSTANCE");
                provider = instance.get(null);
            } catch (NoSuchFieldException e) {
                provider = type.getDeclaredConstructor().newInstance();
            }
            return (UnifiedSettingsProvider) provider;
        } catch (ReflectiveOperationException | ClassCastException e) {
            throw new IllegalStateException("Unified Settings provider " + className + " cannot be created", e);
        }
    }
}
