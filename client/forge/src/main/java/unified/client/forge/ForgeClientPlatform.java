package unified.client.forge;

import java.nio.file.Path;
import net.minecraft.SharedConstants;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.fml.loading.FMLPaths;
import unified.client.ClientPlatform;
import unified.client.LoaderHooks;
import unified.release.Platform;

/** Forge's {@link ClientPlatform}: FML's configuration directory and mod list. */
final class ForgeClientPlatform implements ClientPlatform {
    private final ForgeHooks hooks;

    ForgeClientPlatform(ForgeHooks hooks) {
        this.hooks = hooks;
    }

    @Override
    public Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public boolean isModLoaded(String modId) {
        return hooks.isLoaded(modId);
    }

    @Override
    public boolean isDevelopmentEnvironment() {
        return !FMLLoader.isProduction();
    }

    @Override
    public Platform releasePlatform() {
        return Platform.FORGE;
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
