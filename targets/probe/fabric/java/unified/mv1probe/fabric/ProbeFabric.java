package unified.mv1probe.fabric;

import java.nio.file.Path;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import unified.mv1probe.ProbeCore;
import unified.mv1probe.ProbePlatform;

/** Fabric client entry point of the MV1 anchor probe; the same source on 26.4 and 1.21.11. */
public final class ProbeFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        FabricLoader loader = FabricLoader.getInstance();
        ProbeCore.bootstrap(new ProbePlatform() {
            @Override
            public String loader() {
                return "fabric";
            }

            @Override
            public String loaderVersion() {
                return version(loader, "fabricloader");
            }

            @Override
            public String minecraft() {
                return version(loader, "minecraft");
            }

            @Override
            public Path gameDir() {
                return loader.getGameDir();
            }

            @Override
            public Path configDir() {
                return loader.getConfigDir();
            }
        }, "fabric:client");
    }

    private static String version(FabricLoader loader, String id) {
        return loader.getModContainer(id).map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
    }
}
