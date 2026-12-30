package unified.client.neoforge.viewer;

import java.util.Collection;
import java.util.List;
import me.shedaniel.rei.api.client.plugins.REIClientPlugin;
import me.shedaniel.rei.api.common.plugins.REIPluginProvider;
import me.shedaniel.rei.forge.REIPluginLoaderClient;
import net.neoforged.fml.ModList;
import unified.qol.core.gui.RecipeViewers;
import unified.qol.viewer.UnifiedReiPlugin;

/**
 * REI finds its plugins on NeoForge by this annotation alone (RV4); without REI nothing loads the class.
 *
 * <p>A provider, not the plugin itself: REI creates an annotated plugin twice while mods load, once for each of its two
 * plugin lists, while Fabric's entry point is one object. This way there is one Unified plugin on both.
 */
@REIPluginLoaderClient
public final class UnifiedReiNeoForge implements REIPluginProvider<REIClientPlugin> {
    private static String reiVersion() {
        return ModList.get().getModContainerById(RecipeViewers.REI)
                .map(mod -> mod.getModInfo().getVersion().toString()).orElse("");
    }

    private static final class Holder {
        private static final Collection<REIClientPlugin> PLUGIN = List.of(new UnifiedReiPlugin(ReiFaults.menuCrashes(reiVersion())));
    }

    @Override
    public Collection<REIClientPlugin> provide() {
        return Holder.PLUGIN;
    }

    @Override
    public Class<REIClientPlugin> getPluginProviderClass() {
        return REIClientPlugin.class;
    }
}
