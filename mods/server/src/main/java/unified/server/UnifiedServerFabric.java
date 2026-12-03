package unified.server;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.protocol.wire.FrameCarrier;

/**
 * Unified Server Fabric entrypoint. Runs on dedicated servers and in the client process (for its integrated server);
 * touches no client class. Reads its configuration once; when disabled it registers nothing, so the channel is never
 * announced and clients stay client-only. Otherwise it registers the channel and one receiver; all work happens only
 * when a player sends a frame.
 */
public final class UnifiedServerFabric implements ModInitializer {
    public static final String MOD_ID = "unified_server";
    static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static volatile CompanionServer current;

    /** The companion of the running server, or {@code null} (none running, or disabled). */
    public static CompanionServer current() {
        return current;
    }

    @Override
    public void onInitialize() {
        ServerConfig config = ServerConfig.load(FabricLoader.getInstance().getConfigDir().resolve(ServerConfig.FILE_NAME),
                LOGGER);
        if (!config.enabled()) {
            LOGGER.info("Unified Server Fabric is disabled by {}", ServerConfig.FILE_NAME);
            return;
        }
        CompanionPayload.register(LOGGER);
        ServerPlayNetworking.registerGlobalReceiver(CompanionPayload.TYPE, (payload, context) ->
                receive(context.player(), payload));
        ServerLifecycleEvents.SERVER_STARTING.register(server -> current = new CompanionServer(server, config, LOGGER));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> current = null);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            CompanionServer companion = current;
            if (companion != null) {
                companion.disconnect(handler.player.getUUID());
            }
        });
        LOGGER.info("Unified Server Fabric initialized (trial spawner cooldown {})",
                config.trialSpawnerCooldown() ? "on" : "off");
    }

    /** Server thread: Fabric runs play payload handlers there. */
    private static void receive(ServerPlayer player, CustomPacketPayload payload) {
        CompanionServer companion = current;
        if (companion == null || !(payload instanceof FrameCarrier carrier)) {
            return;
        }
        companion.receive(player, carrier.frame(), bytes -> {
            if (ServerPlayNetworking.canSend(player, CompanionPayload.TYPE)) {
                ServerPlayNetworking.send(player, new CompanionPayload(bytes));
            }
        });
    }
}
