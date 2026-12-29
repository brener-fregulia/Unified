package unified.client.neoforge.viewer;

import me.shedaniel.rei.forge.REIPluginClient;
import unified.qol.viewer.UnifiedReiPlugin;

/** REI finds its plugins on NeoForge by this annotation alone (RV4); without REI nothing loads the class. */
@REIPluginClient
public final class UnifiedReiNeoForge extends UnifiedReiPlugin {
}
