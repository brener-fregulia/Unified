package unified.qol.core.companion;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.protocol.server.CompanionConfig;
import unified.protocol.wire.FrameCarrier;
import unified.server.common.CompanionServer;

/**
 * The integrated server's own companion (SC8, revised Q-SC4 [Approved 2026-12-11]): in singleplayer and as a LAN host,
 * Unified Client answers its own player's queries from the integrated server, with the same core Unified Server
 * Fabric runs ({@link CompanionServer}, nested {@code unified_server_common}) and the same protocol, budgets and
 * validation. Nothing new crosses the network.
 *
 * <ul>
 *   <li><b>Only the host.</b> The receiver is registered per connection, for the integrated server's owner only, so the
 *       channel is never announced to LAN guests: they stay client-only unless a server companion is installed.</li>
 *   <li><b>Never with Unified Server Fabric.</b> When {@code unified_server} is loaded it serves the integrated server
 *       itself; this host registers nothing (no second receiver, session or provider).</li>
 *   <li><b>Never on a dedicated server</b>, including one started in the same process.</li>
 *   <li><b>Lazy.</b> Start-up registers three event listeners; the companion is created when the host joins and dropped
 *       when the server stops, so nothing crosses worlds.</li>
 * </ul>
 */
public final class IntegratedHost {
    private static final Logger LOGGER = LoggerFactory.getLogger("unified_client/companion");
    private static final String SERVER_COMPANION = "unified_server";

    /** The running host companion; server thread only (created on the owner's connection, dropped on stop). */
    private static CompanionServer current;
    private static MinecraftServer currentServer;
    /** Development game tests only: no receiver for connections made while set, as in a world without the host. */
    private static volatile boolean suspended;

    private IntegratedHost() {
    }

    /** Called once from the client initializer, after the payload types are registered. */
    public static void register() {
        if (FabricLoader.getInstance().isModLoaded(SERVER_COMPANION)) {
            LOGGER.debug("Unified Server Fabric is installed: it serves the integrated server; no local host");
            return;
        }
        ServerPlayConnectionEvents.INIT.register((handler, server) -> init(handler.player, server));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            if (current != null && currentServer == server) {
                current.disconnect(handler.player.getUUID());
            }
        });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
            CompanionServer host = current;
            if (host != null && currentServer == server) {
                host.tick(); // SC9.2: deferred OFFER_CHANGED only; returns at once when none is pending
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            if (currentServer == server) {
                current = null;
                currentServer = null;
            }
        });
    }

    private static void init(ServerPlayer player, MinecraftServer server) {
        if (suspended || server.isDedicatedServer() || !server.isSingleplayerOwner(player.nameAndId())) {
            return;
        }
        if (currentServer != server) {
            // The host's own file is not read: the defaults, with the Shulker summary added for the host by the core.
            current = new CompanionServer(server, CompanionConfig.defaults(), LOGGER);
            current.outbound(IntegratedHost::sendFrame);
            // SC9.2: the host offers unified:admin with INFO only (it has no file to administer).
            current.attachAdmin(new HostAdmin());
            // SA2: Shulker Access for the owner only (Q-SA9): LAN guests never reach this receiver, and the engine
            // re-checks ownership on every frame.
            current.attachShulkerAccess(new unified.server.common.shulker.ShulkerEngine(
                    p -> p.level().getServer() == server && server.isSingleplayerOwner(p.nameAndId()),
                    LoggerFactory.getLogger("unified_client/shulker_access")));
            currentServer = server;
        }
        CompanionServer host = current;
        ServerPlayNetworking.registerReceiver(player.connection, CompanionPayload.TYPE, (payload, context) -> {
            if (current == host && payload instanceof FrameCarrier carrier) {
                host.receive(context.player(), carrier.frame(), bytes -> {
                    if (holdShulkerResults && bytes.length > 0 && (bytes[0] & 0xFF) == SA_RESULT) {
                        HELD.add(new Object[] {context.player(), bytes}); // development: a result that arrives late
                        return;
                    }
                    if (ServerPlayNetworking.canSend(context.player(), CompanionPayload.TYPE)) {
                        ServerPlayNetworking.send(context.player(), new CompanionPayload(bytes));
                    }
                });
            }
        });
    }

    private static void sendFrame(ServerPlayer player, byte[] frame) {
        if (ServerPlayNetworking.canSend(player, CompanionPayload.TYPE)) {
            ServerPlayNetworking.send(player, new CompanionPayload(frame));
        }
    }

    /** INFO only: no live configuration (other operations are UNSUPPORTED_OPERATION), so no permission gives more. */
    private static final class HostAdmin implements unified.protocol.server.AdminDesk.Backend<ServerPlayer> {
        @Override
        public unified.protocol.admin.AdminPayload.Info info() {
            String version = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("unified_client")
                    .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("unknown");
            return unified.protocol.server.SourceAdmin.info(version,
                    unified.protocol.NamespacedId.of("unified", "integrated"),
                    net.minecraft.SharedConstants.getCurrentVersion().name());
        }

        @Override
        public boolean mayRead(ServerPlayer player) {
            return false;
        }

        @Override
        public boolean mayChange(ServerPlayer player) {
            return false;
        }

        @Override
        public unified.protocol.server.LiveConfig live() {
            return null;
        }

        @Override
        public java.util.List<unified.protocol.admin.AdminPayload.Check> checks() {
            return java.util.List.of();
        }
    }

    /**
     * Development game tests only (never called by production code): connections made while suspended get no
     * receiver, so the client behaves exactly as in a world without a host (client-only Target Info scenes).
     */
    public static void suspendForDevelopment(boolean value) {
        suspended = value;
    }

    private static final int SA_RESULT = unified.protocol.message.MessageType.SA_RESULT.code();
    /** Development game tests only: hold SA_RESULT frames (a lost or late answer); never set in production. */
    private static volatile boolean holdShulkerResults;
    private static final java.util.List<Object[]> HELD = new java.util.ArrayList<>();

    /** Development game tests only (server thread): hold Shulker Access results, or stop holding them. */
    public static void holdShulkerResultsForDevelopment(boolean hold) {
        holdShulkerResults = hold;
    }

    /** Development game tests only (server thread): delivers the held results now, late. */
    public static int releaseShulkerResultsForDevelopment() {
        int n = HELD.size();
        for (Object[] held : HELD) {
            sendFrame((ServerPlayer) held[0], (byte[]) held[1]);
        }
        HELD.clear();
        return n;
    }

    /** The running host companion, or {@code null}; for development game tests (server thread). */
    public static CompanionServer current() {
        return current;
    }
}
