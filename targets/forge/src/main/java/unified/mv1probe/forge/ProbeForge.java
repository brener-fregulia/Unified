package unified.mv1probe.forge;

import java.nio.file.Path;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;
import unified.mv1probe.ProbeCore;
import unified.mv1probe.ProbePlatform;

/** Compile-only Forge adapter for the modern anchor. */
@Mod("unified_mv1probe")
public final class ProbeForge {
    public ProbeForge() {
        ProbeCore.bootstrap(new ProbePlatform() {
            @Override
            public String loader() {
                return "forge";
            }

            @Override
            public String loaderVersion() {
                return version("forge");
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
        }, "forge:@Mod");
    }

    private static String version(String id) {
        return ModList.getModContainerById(id).map(c -> c.getModInfo().getVersion().toString()).orElse("?");
    }
}
