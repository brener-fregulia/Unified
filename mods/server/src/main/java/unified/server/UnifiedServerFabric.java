package unified.server;

import com.google.gson.GsonBuilder;
import com.google.gson.ToNumberPolicy;
import java.util.function.Function;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.CompanionDiagnostics;
import unified.protocol.server.ConfigFile;
import unified.protocol.server.LiveConfig;
import unified.protocol.server.SourceAdmin;
import unified.protocol.NamespacedId;
import unified.protocol.ProtocolLimits;
import unified.release.Platform;
import unified.release.Product;
import unified.update.ServerUpdates;
import unified.update.UpdateChecker;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import unified.protocol.wire.FrameCarrier;
import unified.server.common.CompanionServer;

/**
 * Unified Server Fabric entrypoint. Runs on dedicated servers and in the client process (for its integrated server);
 * touches no client class. Loads its configuration once at start (leniently); when enabled it registers the channel's
 * receiver, which is what announces {@code unified:companion} to clients, and all work happens only when a player sends
 * a frame.
 *
 * <p>Administration (SC7, SC9.1): {@code /unified} ({@link FabricAdminCommand}) is registered even when the companion
 * is disabled. {@code /unified config set} and {@code /unified reload} change the configuration live
 * ({@link LiveConfig}): a provider or limit change reconfigures the running endpoint; {@code enabled} registers or
 * unregisters the receiver at run time. Fabric then announces or withdraws the channel to connected players (verified
 * in fabric-networking-api-v1 6.4.1 bytecode); disabling first ends every session with a BYE.
 */
public final class UnifiedServerFabric implements ModInitializer {
    public static final String MOD_ID = "unified_server";
    static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    /** The companion's own policy file in Fabric's config directory (Q-SC11). */
    public static final String CONFIG_FILE = "unified-server.json";

    static final String NAME = "Unified Server Fabric";

    /**
     * Gson keeping the text of numbers, so a live change writes back unknown keys' numbers exactly as they were and
     * objects keep their key order.
     */
    static final Function<String, Object> PARSER = json -> new GsonBuilder()
            .setObjectToNumberStrategy(ToNumberPolicy.LAZILY_PARSED_NUMBER).create().fromJson(json, Object.class);

    private static volatile CompanionServer current;
    private static volatile LiveConfig live;
    private static volatile MinecraftServer running;
    /** UPD2: a dedicated server's own opt-in update check; null without one. */
    private static volatile ServerUpdates updates;
    /** Set once both play directions of the channel are registered (by this mod or another Unified mod). */
    private static volatile boolean channelRegistered;

    /** The companion of the running server, or {@code null} (none running, or disabled). */
    public static CompanionServer current() {
        return current;
    }

    /** The configuration in use and how it was loaded; {@code null} before initialization. */
    static CompanionConfig.Loaded config() {
        LiveConfig l = live;
        return l == null ? null : l.loaded();
    }

    /** The live configuration (SC9.1); {@code null} before initialization. */
    static LiveConfig live() {
        return live;
    }

    /** UPD2: the {@code /unified status} line of the update check, or null while it is off. */
    static String updateStatus() {
        ServerUpdates check = updates;
        return check != null ? check.status() : running != null && live.config().updatesCheck()
                ? "not checked on an integrated server; Unified Client has its own check" : null;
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
        var file = FabricLoader.getInstance().getConfigDir().resolve(CONFIG_FILE);
        CompanionConfig.Loaded loaded = CompanionConfig.loadReport(file, PARSER);
        loaded.warnings().forEach(LOGGER::warn);
        live = new LiveConfig(loaded, new ConfigFile(file, PARSER, ConfigFile.FILES), UnifiedServerFabric::apply,
                new LiveConfig.Log() {
                    @Override
                    public void info(String line) {
                        LOGGER.info(line);
                    }

                    @Override
                    public void warn(String line) {
                        LOGGER.warn(line);
                    }
                });
        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) ->
                FabricAdminCommand.register(dispatcher, LOGGER));
        // Payload types are inert: only the receiver announces the channel, so registering them always is harmless and
        // lets the companion be enabled live.
        CompanionPayload.register(LOGGER);
        channelRegistered = true;
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            running = server;
            if (server.isDedicatedServer()) {
                updates = new ServerUpdates(() -> UpdateChecker.create(Product.SERVER, Platform.FABRIC, version(),
                        SharedConstants.getCurrentVersion().name(), ProtocolLimits.PROTOCOL_VERSION,
                        ProtocolLimits.PROTOCOL_VERSION, FabricLoader.getInstance().getConfigDir()
                                .resolve("unified-server-updates"), LOGGER::debug), LOGGER::info);
                updates.configure(live.config().updatesCheck());
            }
            if (live.config().enabled()) {
                start(server, live.config());
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            stop(false);
            running = null;
            if (updates != null) {
                updates.close();
                updates = null;
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            CompanionServer companion = current;
            if (companion != null) {
                companion.tick(); // SC9.2: deferred OFFER_CHANGED only; returns at once when none is pending
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            CompanionServer companion = current;
            if (companion != null) {
                companion.disconnect(handler.player.getUUID());
            }
        });
        if (loaded.config().enabled()) {
            registerReceiver();
        }
        // Disabled: no receiver, so the channel is never announced and clients stay client-only.
        LOGGER.info(CompanionDiagnostics.startupLine(NAME, version(), loaded));
        String notice = CompanionDiagnostics.shulkerNotice(NAME, loaded.config());
        if (notice != null) {
            LOGGER.warn(notice);
        }
    }

    private static void registerReceiver() {
        ServerPlayNetworking.registerGlobalReceiver(CompanionPayload.TYPE, (payload, context) ->
                receive(context.player(), payload));
    }

    private static void start(MinecraftServer server, CompanionConfig config) {
        CompanionServer companion = new CompanionServer(server, config, LOGGER);
        companion.outbound(UnifiedServerFabric::sendFrame);
        companion.attachAdmin(adminBackend(server));
        if (server.isDedicatedServer() && config.shulkerAccess()) attachAccess(companion);
        current = companion;
    }

    /**
     * SC9.2: typed administration with the same permissions ({@code unified:admin}, {@code unified:admin.config}),
     * checks and LiveConfig as {@code /unified}; permissions are evaluated on every request.
     */
    public static SourceAdmin<ServerPlayer> adminBackend(MinecraftServer server) {
        return adminBackend(server, ServerPlayer::createCommandSourceStack);
    }

    /** {@link #adminBackend(MinecraftServer)} with the command source a player's permissions are read from. */
    public static SourceAdmin<ServerPlayer> adminBackend(MinecraftServer server,
            java.util.function.Function<ServerPlayer, net.minecraft.commands.CommandSourceStack> source) {
        return new SourceAdmin<>(() -> new FabricDiagnostics(server), NamespacedId.of("unified", "fabric"),
                player -> FabricAdminCommand.permission().test(source.apply(player)),
                player -> FabricAdminCommand.configPermission().test(source.apply(player)));
    }

    /** The Shulker Access permission on a dedicated server: {@code unified:shulker_access}, or operator level 2. */
    static java.util.function.Predicate<net.minecraft.commands.CommandSourceStack> shulkerPermission() {
        return net.fabricmc.fabric.api.permission.v1.PermissionPredicates.require(
                net.minecraft.resources.Identifier.fromNamespaceAndPath("unified", "shulker_access"),
                net.minecraft.server.permissions.PermissionLevel.GAMEMASTERS);
    }

    private static void attachAccess(CompanionServer companion) {
        var permission = shulkerPermission();
        companion.attachShulkerAccess(new unified.server.common.shulker.ShulkerEngine(player ->
                current == companion && live.config().enabled() && live.config().shulkerAccess()
                        && permission.test(player.createCommandSourceStack()), LOGGER, true));
    }

    private static void sendFrame(ServerPlayer player, byte[] frame) {
        if (ServerPlayNetworking.canSend(player, CompanionPayload.TYPE)) {
            ServerPlayNetworking.send(player, new CompanionPayload(frame));
        }
    }

    /** Drops the running companion; {@code bye} first ends every session with a BYE (live disable). */
    private static void stop(boolean bye) {
        CompanionServer companion = current;
        current = null;
        if (companion != null && bye) {
            companion.byeAll(UnifiedServerFabric::sendFrame);
        }
    }

    /** {@link LiveConfig.Applier}: server thread (commands run there). */
    static void apply(CompanionConfig previous, CompanionConfig next) {
        if (previous.enabled() != next.enabled()) {
            if (next.enabled()) {
                if (ServerPlayNetworking.getGlobalReceivers().contains(CompanionPayload.TYPE.id())) {
                    ServerPlayNetworking.unregisterGlobalReceiver(CompanionPayload.TYPE.id());
                }
                registerReceiver();
                MinecraftServer server = running;
                if (server != null) {
                    start(server, next);
                }
            } else {
                stop(true);
                ServerPlayNetworking.unregisterGlobalReceiver(CompanionPayload.TYPE.id());
            }
        } else {
            CompanionServer companion = current;
            if (companion != null) {
                companion.reconfigure(next);
                if (running != null && running.isDedicatedServer() && previous.shulkerAccess() != next.shulkerAccess()) {
                    if (next.shulkerAccess()) attachAccess(companion);
                    else companion.attachShulkerAccess(null);
                }
            }
        }
        if (updates != null) {
            updates.configure(next.updatesCheck());
        }
        if (!previous.shulkerSummary() || !previous.enabled()) {
            String notice = CompanionDiagnostics.shulkerNotice(NAME, next);
            if (notice != null) {
                LOGGER.warn(notice);
            }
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
