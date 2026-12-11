package unified.server;

import com.google.gson.Gson;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.CompanionDiagnostics;
import unified.protocol.wire.FrameCarrier;
import unified.server.common.CompanionServer;

/**
 * Unified Server Fabric entrypoint. Runs on dedicated servers and in the client process (for its integrated server);
 * touches no client class. Reads its configuration once; when disabled it registers nothing, so the channel is never
 * announced and clients stay client-only. Otherwise it registers the channel and one receiver; all work happens only
 * when a player sends a frame.
 *
 * <p>Administration (SC7): the read-only {@code /unified} command ({@link FabricAdminCommand}) is registered even when
 * the companion is disabled, so an administrator can see why; it never registers the channel.
 */
public final class UnifiedServerFabric implements ModInitializer {
    public static final String MOD_ID = "unified_server";
    static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    /** The companion's own policy file in Fabric's config directory (Q-SC11). */
    public static final String CONFIG_FILE = "unified-server.json";

    static final String NAME = "Unified Server Fabric";

    private static volatile CompanionServer current;
    private static volatile CompanionConfig.Loaded config;
    /** Set once both play directions of the channel are registered (by this mod or another Unified mod). */
    private static volatile boolean channelRegistered;

    /** The companion of the running server, or {@code null} (none running, or disabled). */
    public static CompanionServer current() {
        return current;
    }

    /** The configuration in use and how it was loaded; {@code null} before initialization. */
    static CompanionConfig.Loaded config() {
        return config;
    }

    static boolean channelRegistered() {
        return channelRegistered;
    }

    static String version() {
        return FabricLoader.getInstance().getModContainer(MOD_ID)
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("unknown");
    }

    @Override
    public void onInitialize() {
        CompanionConfig.Loaded loaded = CompanionConfig.loadReport(
                FabricLoader.getInstance().getConfigDir().resolve(CONFIG_FILE),
                json -> new Gson().fromJson(json, Object.class));
        loaded.warnings().forEach(LOGGER::warn);
        config = loaded;
        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) ->
                FabricAdminCommand.register(dispatcher, LOGGER));
        if (loaded.config().enabled()) {
            CompanionPayload.register(LOGGER);
            channelRegistered = true;
            ServerPlayNetworking.registerGlobalReceiver(CompanionPayload.TYPE, (payload, context) ->
                    receive(context.player(), payload));
            ServerLifecycleEvents.SERVER_STARTING.register(server ->
                    current = new CompanionServer(server, loaded.config(), LOGGER));
            ServerLifecycleEvents.SERVER_STOPPED.register(server -> current = null);
            ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
                CompanionServer companion = current;
                if (companion != null) {
                    companion.disconnect(handler.player.getUUID());
                }
            });
        }
        // Disabled: nothing registered, so the channel is never announced and clients stay client-only.
        LOGGER.info(CompanionDiagnostics.startupLine(NAME, version(), loaded));
        String notice = CompanionDiagnostics.shulkerNotice(NAME, loaded.config());
        if (notice != null) {
            LOGGER.warn(notice);
        }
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
