package unified.mlspike.fabric;

import net.fabricmc.api.ModInitializer;
import unified.mlspike.SpikeCommon;

/** Side-independent entry point (also runs on a dedicated server): must not touch client classes. */
public final class MlSpikeFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        SpikeCommon.init(FabricPlatform.INSTANCE);
    }
}
