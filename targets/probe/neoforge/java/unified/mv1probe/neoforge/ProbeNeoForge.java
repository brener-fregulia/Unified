package unified.mv1probe.neoforge;

import java.nio.file.Path;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import unified.mv1probe.ProbeCore;
import unified.mv1probe.ProbePlatform;

/** NeoForge client entry point of the MV1 anchor probe; the same source on 26.4 and 1.21.11. */
@Mod(value = "unified_mv1probe", dist = Dist.CLIENT)
public final class ProbeNeoForge {
    public ProbeNeoForge() {
        ProbeCore.bootstrap(new ProbePlatform() {
            @Override
            public String loader() {
                return "neoforge";
            }

            @Override
            public String loaderVersion() {
                return version("neoforge");
            }

            @Override
            public String minecraft() {
                return version("minecraft");
            }

            @Override
            public Path gameDir() {
                return FMLPaths.GAMEDIR.get();
            }

            @Override
            public Path configDir() {
                return FMLPaths.CONFIGDIR.get();
            }
        }, "neoforge:@Mod(dist=CLIENT)");
    }

    private static String version(String id) {
        return ModList.get().getModContainerById(id).map(c -> c.getModInfo().getVersion().toString()).orElse("?");
    }
}
