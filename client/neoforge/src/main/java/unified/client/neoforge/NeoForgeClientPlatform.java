package unified.client.neoforge;

import java.nio.file.Path;
import net.minecraft.SharedConstants;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.FMLPaths;
import unified.client.ClientPlatform;
import unified.client.LoaderHooks;
import unified.release.Platform;

/** NeoForge's {@link ClientPlatform}: FML's configuration directory and mod list. */
final class NeoForgeClientPlatform implements ClientPlatform {
    private final NeoForgeHooks hooks;

    NeoForgeClientPlatform(NeoForgeHooks hooks) {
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
        return !FMLLoader.getCurrent().isProduction();
    }

    @Override
    public Platform releasePlatform() {
        return Platform.NEOFORGE;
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
