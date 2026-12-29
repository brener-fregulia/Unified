package unified.client.neoforge.viewer;

import java.util.Collection;
import java.util.List;
import me.shedaniel.rei.api.client.plugins.REIClientPlugin;
import me.shedaniel.rei.api.common.plugins.REIPluginProvider;
import me.shedaniel.rei.forge.REIPluginClient;
import unified.qol.viewer.UnifiedReiPlugin;

/**
 * REI finds its plugins on NeoForge by this annotation alone (RV4); without REI nothing loads the class.
 *
 * <p>A provider, not the plugin itself: on NeoForge REI creates the annotated class again for every reload and every kind
 * of plugin, while Fabric's entry point is one object. There is one Unified plugin per game on both.
 */
@REIPluginClient
public final class UnifiedReiNeoForge implements REIPluginProvider<REIClientPlugin> {
    private static final class Holder {
        private static final Collection<REIClientPlugin> PLUGIN = List.of(new UnifiedReiPlugin());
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
