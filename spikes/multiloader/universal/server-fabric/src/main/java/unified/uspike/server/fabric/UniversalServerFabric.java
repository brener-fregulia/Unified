package unified.uspike.server.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import unified.uspike.server.ServerCore;

/** Fabric's only entry into the universal server: a "main" entrypoint named in fabric.mod.json. */
public final class UniversalServerFabric implements ModInitializer {
    static {
        System.setProperty("unified_userver.adapter.fabric", "initialized");
    }

    @Override
    public void onInitialize() {
        FabricLoader loader = FabricLoader.getInstance();
        String mc = loader.getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString();
        ServerCore.start("fabric", UniversalServerFabric.class, loader.getGameDir(), mc,
                loader.getEnvironmentType().name().toLowerCase(java.util.Locale.ROOT));
        ServerLifecycleEvents.SERVER_STARTED.register(server -> ServerCore.serverStarted(mc, levels(server),
                server.getMaxPlayers()));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> ServerCore.serverStopping());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> ServerCore.shutdown());
    }

    private static int levels(MinecraftServer server) {
        int n = 0;
        for (var ignored : server.getAllLevels()) n++;
        return n;
    }
}
