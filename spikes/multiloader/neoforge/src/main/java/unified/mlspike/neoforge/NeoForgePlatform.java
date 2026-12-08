package unified.mlspike.neoforge;

import java.nio.file.Path;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import unified.mlspike.SpikePlatform;

final class NeoForgePlatform implements SpikePlatform {
    static final NeoForgePlatform INSTANCE = new NeoForgePlatform();

    @Override public String loaderName() { return "neoforge"; }
    @Override public Path configDir() { return FMLPaths.CONFIGDIR.get(); }
    @Override public Path gameDir() { return FMLPaths.GAMEDIR.get(); }
    @Override public boolean isModLoaded(String modId) { return ModList.get().isLoaded(modId); }
}
