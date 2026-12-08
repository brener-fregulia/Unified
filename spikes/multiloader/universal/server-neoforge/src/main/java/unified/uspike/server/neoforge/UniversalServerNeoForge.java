package unified.uspike.server.neoforge;

import java.util.Locale;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import unified.uspike.server.ServerCore;

/** NeoForge's only entry into the universal server: the one @Mod class in the JAR (both dists). */
@Mod(ServerCore.MOD_ID)
public final class UniversalServerNeoForge {
    static {
        System.setProperty("unified_userver.adapter.neoforge", "initialized");
    }

    public UniversalServerNeoForge() {
        String mc = ModList.get().getModContainerById("minecraft").orElseThrow().getModInfo().getVersion().toString();
        ServerCore.start("neoforge", UniversalServerNeoForge.class, FMLPaths.GAMEDIR.get(), mc,
                FMLEnvironment.getDist().name().toLowerCase(Locale.ROOT).replace("dedicated_", ""));
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> ServerCore.serverStarted(mc, levels(e.getServer()),
                e.getServer().getMaxPlayers()));
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> ServerCore.serverStopping());
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> ServerCore.shutdown());
    }

    private static int levels(MinecraftServer server) {
        int n = 0;
        for (var ignored : server.getAllLevels()) n++;
        return n;
    }
}
