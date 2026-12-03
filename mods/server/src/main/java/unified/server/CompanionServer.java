package unified.server;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.UUID;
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
import unified.protocol.message.MessageType;
import unified.protocol.message.ServerLimits;
import unified.protocol.negotiation.Negotiation;
import unified.protocol.negotiation.ServerOffer;
import unified.protocol.server.Admission;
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
 * who completed a handshake, plus the tick of each online player's last HELLO; every other player costs nothing.
 * Frames are handled on the server thread (Fabric schedules play payload handlers there), so no locks are needed.
 *
 * <p>Every frame first goes through {@link Admission} (SC3.1, Q-SC13), which needs only the first byte: frames from
 * players without a session (other than HELLO), frames from a session that is quiet after a BUSY or FAILURE, and
 * HELLOs within a second of the last one are dropped without decoding, reply or log line. Only admitted frames are
 * decoded, and their whole server-thread cost (decoding, validation, reply) is charged to the time budget.
 */
public final class CompanionServer {
    /** Counters for tests and diagnostics; never persisted. */
    public record Stats(long queries, long answered, long busy, long ignored, long dropped, long malformed,
            long providerFailures, long processedNanos) {
    }

    static final int HELLO_INTERVAL_TICKS = 20;
    private static final int HELLO = MessageType.HELLO.code();

    private final MinecraftServer server;
    private final ServerConfig config;
    private final ServerOffer offer;
    private final Admission admission;
    private final MonotonicClock clock;
    private final SplittableRandom sessionIds = new SplittableRandom();
    private final Map<UUID, ServerSession> participants = new HashMap<>();
    /** Tick of each player's last answered HELLO; removed on disconnect, so bounded by online players. */
    private final Map<UUID, Long> helloTicks = new HashMap<>();
    private final RateLimitedLog log;
    private long queries, answered, busy, ignored, dropped, malformed, providerFailures, processedNanos;
    private ValidationStep lastStep;

    public CompanionServer(MinecraftServer server, ServerConfig config, Logger logger) {
        this(server, config, logger, MonotonicClock.system());
    }

    /** With an injectable clock, for tests (token buckets and quiet windows follow it). */
    public CompanionServer(MinecraftServer server, ServerConfig config, Logger logger, MonotonicClock clock) {
        this.server = server;
        this.config = config;
        this.clock = clock;
        List<Grant> grants = config.trialSpawnerCooldown() ? List.of(TrialSpawnerCooldown.GRANT) : List.of();
        this.offer = new ServerOffer(ProtocolLimits.PROTOCOL_VERSION, ProtocolLimits.PROTOCOL_VERSION, grants,
                new ServerLimits(config.requestsPerSecond(), config.burst(), ProtocolLimits.MAX_QUERY_ITEMS));
        this.admission = new Admission(new RequestBudget(config.requestsPerTick()),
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
        ServerSession session = participants.get(id);
        long tick = server.getTickCount();
        Admission.Verdict verdict = admission.admit(session, frame, tick);
        switch (verdict) {
            case DROP_UNNEGOTIATED -> {
                ignored++;
                return;
            }
            case DROP_QUIET -> {
                dropped++;
                return;
            }
            case BUSY_PLAYER, BUSY_SERVER -> {
                int requestId = Admission.peekRequestId(frame);
                if (requestId > 0) {
                    busy++;
                    send(reply, new Message.Busy(requestId, admission.retryMillis()));
                } else {
                    dropped++;
                }
                log.rejection(ValidationStep.RATE_LIMIT);
                return;
            }
            case QUERY_ADMITTED, DECODE -> {
            }
        }
        if (frame.length > 0 && (frame[0] & 0xFF) == HELLO && !helloAllowed(id, tick)) {
            ignored++;
            return;
        }
        long started = clock.nanos();
        try {
            process(player, id, session, frame, reply);
        } finally {
            long spent = clock.nanos() - started;
            processedNanos += spent;
            admission.charge(tick, spent);
        }
    }

    private boolean helloAllowed(UUID id, long tick) {
        Long last = helloTicks.get(id);
        if (last != null && tick - last < HELLO_INTERVAL_TICKS) {
            return false;
        }
        helloTicks.put(id, tick);
        return true;
    }

    private void process(ServerPlayer player, UUID id, ServerSession session, byte[] frame, Consumer<byte[]> reply) {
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
                } else {
                    admission.quietAfterFailure(session);
                }
            }
            case Inbound.HelloReceived hello -> {
                Message answer = Negotiation.answer(hello.hello(), offer, nextSessionId());
                if (answer instanceof Message.Welcome welcome) {
                    participants.put(id, ServerSession.open(welcome, clock));
                } else {
                    participants.remove(id);
                }
                send(reply, answer);
            }
            case Inbound.ByeReceived bye -> participants.remove(id);
            case Inbound.QueryReceived query -> {
                queries++;
                QueryPipeline.Outcome outcome = QueryPipeline.answerAdmitted(session, query.query(),
                        new FabricTargetChecks(player, config));
                lastStep = outcome.step();
                if (outcome.reply() instanceof Message.Result) {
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

    /** Drops the player's session and HELLO throttle (disconnect). */
    public void disconnect(UUID player) {
        participants.remove(player);
        helloTicks.remove(player);
    }

    /** Entries kept for online players' HELLO throttling; for tests and diagnostics. */
    public int helloEntries() {
        return helloTicks.size();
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
        return new Stats(queries, answered, busy, ignored, dropped, malformed, providerFailures, processedNanos);
    }
}
