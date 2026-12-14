package unified.server.common;

import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import unified.protocol.MonotonicClock;
import unified.protocol.negotiation.ServerOffer;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.CompanionEndpoint;
import unified.protocol.server.RateLimitedLog;
import unified.protocol.server.TargetChecks;
import unified.protocol.server.ValidationStep;

/**
 * The companion for one running {@link MinecraftServer} (dedicated or integrated): created when the server starts and
 * dropped when it stops, so nothing survives a restart or a singleplayer world change. The protocol itself (early
 * admission, HELLO throttle, sessions, query pipeline; SC3.1) is the shared {@link CompanionEndpoint}, the same code
 * the Paper plugin runs; this class only supplies the player identity, tick counter, transport and
 * {@link VanillaTargetChecks}. Frames are handled on the server thread (Fabric schedules play payload handlers there),
 * so no locks are needed. Vanilla classes only (SC8): Unified Server Fabric and Unified Client's integrated-server host
 * both run it.
 *
 * <p>On an integrated server the endpoint also offers {@code unified:shulker_summary} whatever the file says: its owner
 * is always answered, and {@link VanillaTargetChecks} applies the file to every other player [Approved 2026-12-11].
 */
public final class CompanionServer implements CompanionEndpoint.Platform<ServerPlayer> {
    private final MinecraftServer server;
    private CompanionConfig config;
    private final CompanionEndpoint<ServerPlayer> endpoint;
    /** The reply channel of the frame being handled (server thread only; set for the duration of one call). */
    private Consumer<byte[]> reply;
    /** The sender for frames not answering a received one ({@link #byeAll}); set for the duration of that call. */
    private BiConsumer<ServerPlayer, byte[]> direct;
    /** The adapter's sender for frames answering nothing (SC9.2 {@code OFFER_CHANGED}); {@code null} sends none. */
    private BiConsumer<ServerPlayer, byte[]> outbound;

    public CompanionServer(MinecraftServer server, CompanionConfig config, Logger logger) {
        this(server, config, logger, MonotonicClock.system());
    }

    /** With an injectable clock, for tests (token buckets and quiet windows follow it). */
    public CompanionServer(MinecraftServer server, CompanionConfig config, Logger logger, MonotonicClock clock) {
        this.server = server;
        this.config = config;
        RateLimitedLog log = new RateLimitedLog(new RateLimitedLog.Sink() {
            @Override
            public void warn(String line) {
                logger.warn(line);
            }

            @Override
            public void info(String line) {
                logger.info(line);
            }
        }, config.logRejections(), MonotonicClock.system());
        this.endpoint = new CompanionEndpoint<>(offered(server, config), clock, log, this);
    }

    /** The configuration the endpoint offers: the file's, plus the Shulker summary for an integrated server's host. */
    static CompanionConfig offered(MinecraftServer server, CompanionConfig config) {
        return server.isDedicatedServer() ? config : config.withShulkerSummary(true);
    }

    /** Handles one frame from {@code player}; {@code reply} sends a clientbound frame to that player only. */
    public void receive(ServerPlayer player, byte[] frame, Consumer<byte[]> reply) {
        if (player.hasDisconnected()) {
            // A frame handled after the disconnect event must not open a session that nothing would ever remove.
            return;
        }
        this.reply = reply;
        try {
            endpoint.receive(player, frame, server.getTickCount());
        } finally {
            this.reply = null;
        }
    }

    @Override
    public UUID id(ServerPlayer player) {
        return player.getUUID();
    }

    @Override
    public String name(ServerPlayer player) {
        return player.getGameProfile().name();
    }

    @Override
    public TargetChecks checks(ServerPlayer player) {
        return new VanillaTargetChecks(player, config);
    }

    @Override
    public void send(ServerPlayer player, byte[] frame) {
        if (reply != null) {
            reply.accept(frame);
        } else if (direct != null) {
            direct.accept(player, frame);
        } else if (outbound != null) {
            outbound.accept(player, frame);
        }
    }

    @Override
    public ServerPlayer online(UUID id) {
        return server.getPlayerList().getPlayer(id);
    }

    /** SC9.2: how frames that answer nothing reach a player (the adapter's payload sender). */
    public void outbound(BiConsumer<ServerPlayer, byte[]> sender) {
        this.outbound = sender;
    }

    /** Once per server tick: deferred {@code OFFER_CHANGED} frames (SC9.2; cheap when none is pending). */
    public void tick() {
        endpoint.tick();
    }

    /** SC9.2: offers {@code unified:admin} through {@code backend} ({@code null} withdraws it). */
    public void attachAdmin(unified.protocol.server.AdminDesk.Backend<ServerPlayer> backend) {
        endpoint.attachAdmin(backend);
    }

    /**
     * SA2: attaches the Shulker Access engine ({@code unified:shulker_access}); {@code null} detaches it. Only the
     * integrated host calls this in SA2, for its owner; Unified Server Fabric and Paper never do (SA3, SA4).
     */
    public void attachShulkerAccess(unified.server.common.shulker.ShulkerEngine engine) {
        endpoint.attachShulkerAccess(engine);
    }

    /**
     * Applies a configuration changed live (SC9.1; server thread): the provider checks and the endpoint use it from the
     * next frame. See {@link CompanionEndpoint#reconfigure}.
     */
    public void reconfigure(CompanionConfig config) {
        this.config = config;
        endpoint.reconfigure(offered(server, config));
    }

    /** Ends every session with a BYE through {@code sender} (the companion was disabled live; server thread). */
    public void byeAll(BiConsumer<ServerPlayer, byte[]> sender) {
        direct = sender;
        try {
            endpoint.byeAll(id -> server.getPlayerList().getPlayer(id));
        } finally {
            direct = null;
        }
    }

    /** Drops the player's session and HELLO throttle (disconnect). */
    public void disconnect(UUID player) {
        endpoint.disconnect(player);
    }

    /** Entries kept for online players' HELLO throttling; for tests and diagnostics. */
    public int helloEntries() {
        return endpoint.helloEntries();
    }

    public int sessionCount() {
        return endpoint.sessionCount();
    }

    public boolean hasSession(UUID player) {
        return endpoint.hasSession(player);
    }

    public ServerOffer offer() {
        return endpoint.offer();
    }

    /** Where the last query stopped ({@link ValidationStep#RESPONSE} when answered); for tests and diagnostics. */
    public ValidationStep lastStep() {
        return endpoint.lastStep();
    }

    /** The shared endpoint, for read-only diagnostics ({@code /unified}). */
    public CompanionEndpoint<ServerPlayer> endpoint() {
        return endpoint;
    }

    public CompanionEndpoint.Stats stats() {
        return endpoint.stats();
    }
}
