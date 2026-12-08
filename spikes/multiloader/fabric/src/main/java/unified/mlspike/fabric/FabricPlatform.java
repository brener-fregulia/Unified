package unified.mlspike.fabric;

import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import unified.mlspike.SpikePlatform;

final class FabricPlatform implements SpikePlatform {
    static final FabricPlatform INSTANCE = new FabricPlatform();

    @Override public String loaderName() { return "fabric"; }
    @Override public Path configDir() { return FabricLoader.getInstance().getConfigDir(); }
    @Override public Path gameDir() { return FabricLoader.getInstance().getGameDir(); }
    @Override public boolean isModLoaded(String modId) { return FabricLoader.getInstance().isModLoaded(modId); }
}
