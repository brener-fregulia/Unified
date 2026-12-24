package unified.client.fabric;

import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import unified.client.ClientPlatform;
import unified.client.LoaderHooks;
import unified.release.Platform;

/** Fabric's {@link ClientPlatform}: Fabric Loader's configuration directory and mod list. */
final class FabricClientPlatform implements ClientPlatform {
    private final FabricLoader loader = FabricLoader.getInstance();
    private final FabricHooks hooks = new FabricHooks();

    @Override
    public Path configDir() {
        return loader.getConfigDir();
    }

    @Override
    public boolean isModLoaded(String modId) {
        return loader.isModLoaded(modId);
    }

    @Override
    public boolean isDevelopmentEnvironment() {
        return loader.isDevelopmentEnvironment();
    }

    @Override
    public Platform releasePlatform() {
        return Platform.FABRIC;
    }

    @Override
    public LoaderHooks hooks() {
        return hooks;
    }

    @Override
    public String clientVersion() {
        return hooks.clientVersion();
    }

    @Override
    public String minecraftVersion() {
        return SharedConstants.getCurrentVersion().name();
    }
}
