package unified.test.neoforge;

import java.util.Collection;
import java.util.List;
import me.shedaniel.rei.api.client.plugins.REIClientPlugin;
import me.shedaniel.rei.api.common.plugins.REIPluginProvider;
import me.shedaniel.rei.forge.REIPluginClient;
import unified.viewers.ReiProbe;

/** The recipe viewer scenario's one probe; REI creates this provider again for every reload, as Unified's own. */
@REIPluginClient
public final class NeoForgeReiProbe implements REIPluginProvider<REIClientPlugin> {
    private static final class Holder {
        private static final Collection<REIClientPlugin> PROBE = List.of(new ReiProbe());
    }

    @Override
    public Collection<REIClientPlugin> provide() {
        return Holder.PROBE;
    }

    @Override
    public Class<REIClientPlugin> getPluginProviderClass() {
        return REIClientPlugin.class;
    }
}
