package unified.mlspike.neoforge;

import net.neoforged.fml.common.Mod;
import unified.mlspike.SpikeCommon;

/** Side-independent entry point (also constructed on a dedicated server): must not touch client classes. */
@Mod(SpikeCommon.MOD_ID)
public final class MlSpikeNeoForge {
    public MlSpikeNeoForge() {
        SpikeCommon.init(NeoForgePlatform.INSTANCE);
    }
}
