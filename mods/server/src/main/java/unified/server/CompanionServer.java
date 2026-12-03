package unified.server;

import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import unified.protocol.MonotonicClock;
import unified.protocol.ProtocolLimits;
import unified.protocol.capability.TrialSpawnerCooldown;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.Grant;
import unified.protocol.message.Message;
import unified.protocol.message.ServerLimits;
import unified.protocol.negotiation.Negotiation;
import unified.protocol.negotiation.ServerOffer;
import unified.protocol.server.QueryPipeline;
import unified.protocol.server.RequestBudget;
import unified.protocol.server.ServerInbound;
import unified.protocol.server.ServerInbound.Inbound;
import unified.protocol.server.ServerSession;
import unified.protocol.server.TimeBudget;
import unified.protocol.server.ValidationStep;

/**
 * The companion for one running {@link MinecraftServer} (dedicated or integrated): created when the server starts and
 * dropped when it stops, so nothing survives a restart or a singleplayer world change. Holds state only for players
 * who completed a handshake; every other player costs nothing. Frames are handled on the server thread.
 */
public final class CompanionServer {
    /** A negotiated player and the tick of their last HELLO (at most one HELLO per second is answered). */
    private record Participant(ServerSession session, long helloTick) {
    }

    /** Counters for tests and diagnostics; never persisted. */
    public record Stats(long queries, long answered, long busy, long ignored, long malformed, long providerFailures,
            long queryNanos) {
    }

    static final int HELLO_INTERVAL_TICKS = 20;

    private final MinecraftServer server;
    private final ServerConfig config;
    private final ServerOffer offer;
    private final QueryPipeline pipeline;
    private final MonotonicClock clock = MonotonicClock.system();
    private final SplittableRandom sessionIds = new SplittableRandom();
    private final Map<UUID, Participant> participants = new ConcurrentHashMap<>();
    private final RateLimitedLog log;
    private long queries, answered, busy, ignored, malformed, providerFailures, queryNanos;
    private ValidationStep lastStep;

    public CompanionServer(MinecraftServer server, ServerConfig config, Logger logger) {
        this.server = server;
        this.config = config;
        List<Grant> grants = config.trialSpawnerCooldown() ? List.of(TrialSpawnerCooldown.GRANT) : List.of();
        this.offer = new ServerOffer(ProtocolLimits.PROTOCOL_VERSION, ProtocolLimits.PROTOCOL_VERSION, grants,
                new ServerLimits(config.requestsPerSecond(), config.burst(), ProtocolLimits.MAX_QUERY_ITEMS));
        this.pipeline = new QueryPipeline(new RequestBudget(config.requestsPerTick()),
                new TimeBudget(config.maxTickMicros() * 1_000L), clock);
        this.log = new RateLimitedLog(logger, config.logRejections());
    }

    /**
     * Handles one frame from {@code player}; {@code reply} sends a clientbound frame to that player only.
     */
    public void receive(ServerPlayer player, byte[] frame, Consumer<byte[]> reply) {
        if (player.hasDisconnected()) {
            // A frame handled after the disconnect event must not open a session that nothing would ever remove.
            ignored++;
            return;
        }
        UUID id = player.getUUID();
        Participant participant = participants.get(id);
        ServerSession session = participant == null ? null : participant.session();
        Inbound inbound = ServerInbound.classify(session, frame);
        switch (inbound) {
            case Inbound.Ignored ignoredFrame -> ignored++;
            case Inbound.Malformed bad -> {
                malformed++;
                send(reply, bad.reply());
                if (bad.closeSession()) {
                    participants.remove(id);
                    log.warn("Closed the Unified Server session of {} after repeated malformed frames",
                            player.getGameProfile().name());
                }
            }
            case Inbound.HelloReceived hello -> {
                long tick = server.getTickCount();
                if (participant != null && tick - participant.helloTick() < HELLO_INTERVAL_TICKS) {
                    ignored++;
                    return;
                }
                Message answer = Negotiation.answer(hello.hello(), offer, nextSessionId());
                if (answer instanceof Message.Welcome welcome) {
                    participants.put(id, new Participant(ServerSession.open(welcome, clock), tick));
                } else {
                    participants.remove(id);
                }
                send(reply, answer);
            }
            case Inbound.ByeReceived bye -> participants.remove(id);
            case Inbound.QueryReceived query -> {
                queries++;
                long started = clock.nanos();
                QueryPipeline.Outcome outcome = pipeline.answer(session, query.query(), server.getTickCount(),
                        new FabricTargetChecks(player, config));
                queryNanos += clock.nanos() - started;
                lastStep = outcome.step();
                if (outcome.reply() instanceof Message.Busy) {
                    busy++;
                } else if (outcome.reply() instanceof Message.Result) {
                    answered++;
                }
                if (outcome.providerFailures() > 0) {
                    providerFailures += outcome.providerFailures();
                    log.warn("A Unified Server provider failed while answering {}; it answered unavailable",
                            player.getGameProfile().name());
                }
                if (outcome.reply() != null) {
                    send(reply, outcome.reply());
                }
                log.rejection(outcome.step());
            }
        }
    }

    private static void send(Consumer<byte[]> reply, Message message) {
        reply.accept(Codec.encode(message, Direction.CLIENTBOUND));
    }

    private long nextSessionId() {
        long id;
        do {
            id = sessionIds.nextLong();
        } while (id == 0);
        return id;
    }

    /** Drops the player's session (disconnect). */
    public void disconnect(UUID player) {
        participants.remove(player);
    }

    public int sessionCount() {
        return participants.size();
    }

    public boolean hasSession(UUID player) {
        return participants.containsKey(player);
    }

    public ServerOffer offer() {
        return offer;
    }

    /** Where the last query stopped ({@link ValidationStep#RESPONSE} when answered); for tests and diagnostics. */
    public ValidationStep lastStep() {
        return lastStep;
    }

    public Stats stats() {
        return new Stats(queries, answered, busy, ignored, malformed, providerFailures, queryNanos);
    }
}
