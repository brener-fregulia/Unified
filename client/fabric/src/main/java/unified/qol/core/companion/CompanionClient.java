package unified.qol.core.companion;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ServerboundPlayChannelEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.protocol.MonotonicClock;
import unified.protocol.NamespacedId;
import unified.protocol.ProtocolException;
import unified.protocol.ProtocolLimits;
import unified.protocol.Revision;
import unified.protocol.capability.ShulkerBoxSummary;
import unified.protocol.capability.TrialSpawnerCooldown;
import unified.protocol.message.Answer;
import unified.protocol.message.CapabilityQuery;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.FailureCode;
import unified.protocol.message.Message;
import unified.protocol.negotiation.ClientHandshake;
import unified.protocol.negotiation.ClientSession;
import unified.protocol.request.RequestTracker;
import unified.protocol.request.TargetKey;
import unified.protocol.server.TokenBucket;
import unified.protocol.wire.FrameCarrier;

/**
 * The client half of the optional server companion protocol (docs/specifications/unified-server-protocol-v1.md), one
 * state per connection. It sends HELLO only after the server announced {@code unified:companion} (Fabric and Paper
 * both announce plugin channels with {@code minecraft:register} in the play phase), so servers without a companion are
 * never contacted and every connection without one stays client-only. Client thread only.
 */
public final class CompanionClient {
    /** What a capability's consumer hears back. Called on the client thread. */
    public interface Listener {
        /** A RESULT answer for a query this client made; {@code kind} tells whether it is for the current target. */
        void onAnswer(TargetKey key, RequestTracker.Match.Kind kind, Answer answer);

        /** No answer for {@code key} (busy, failure or timeout); do not ask again before {@code retryAfterMillis}. */
        void onNoAnswer(TargetKey key, long retryAfterMillis);

        /** The session ended (disconnect, server stop, BYE, NOT_NEGOTIATED): forget everything. */
        void onSessionEnd();
    }

    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified");
    /** Capabilities this client implements, with the schema it reads. */
    private static final Map<NamespacedId, Integer> UNDERSTOOD = Map.of(TrialSpawnerCooldown.ID,
            TrialSpawnerCooldown.SCHEMA, ShulkerBoxSummary.ID, ShulkerBoxSummary.SCHEMA);
    private static final Identifier CHANNEL = Identifier.parse(ProtocolLimits.CHANNEL);
    private static final long UNAVAILABLE_RETRY_MILLIS = 5_000;
    private static final MonotonicClock CLOCK = MonotonicClock.system();

    private static final Map<NamespacedId, Listener> LISTENERS = new HashMap<>();
    /** Capability of each pending request id, bounded like the tracker's pending ids. */
    private static final Map<Integer, NamespacedId> PENDING = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, NamespacedId> eldest) {
            return size() > 2 * ProtocolLimits.MAX_PENDING_REQUESTS;
        }
    };
    private static boolean installed;
    /** Whether a consumer currently wants the companion (Target Info enabled); no HELLO is sent otherwise. */
    private static BooleanSupplier wanted = () -> false;
    private static ClientHandshake handshake;
    private static RequestTracker tracker;
    private static TokenBucket bucket;
    /** BUSY backoff for the whole connection (the server drops a session's frames until its hint has passed). */
    private static final RetryBackoff BACKOFF = new RetryBackoff();

    private CompanionClient() {
    }

    /** Called once from the client initializer: the channel must be known before any connection starts. */
    public static void registerPayloadTypes() {
        CompanionPayload.register(LOGGER);
    }

    /**
     * Installs the receiver and connection hooks, once, when a consumer (Target Info) is first enabled; until then QoL
     * does not even announce the channel. {@code wanted} is checked before every HELLO, so while the consumer is
     * disabled no session is started (one already open stays idle until the connection ends).
     */
    public static void install(BooleanSupplier wanted) {
        CompanionClient.wanted = wanted;
        if (installed) {
            return;
        }
        installed = true;
        ClientPlayNetworking.registerGlobalReceiver(CompanionPayload.TYPE, (payload, context) -> {
            if (payload instanceof FrameCarrier carrier) {
                receive(carrier.frame());
            }
        });
        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> join());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> end());
        // The server's channel list may arrive after JOIN (Fabric servers announce once the client is ready).
        ServerboundPlayChannelEvents.REGISTER.register((handler, sender, mc, channels) -> {
            if (channels.contains(CHANNEL)) {
                mc.execute(CompanionClient::startIfAnnounced);
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> tick());
        if (Minecraft.getInstance().getConnection() != null) {
            join();
        }
    }

    public static void addListener(NamespacedId capability, Listener listener) {
        LISTENERS.put(capability, listener);
    }

    private static void join() {
        end();
        handshake = new ClientHandshake(ProtocolLimits.PROTOCOL_VERSION, ProtocolLimits.PROTOCOL_VERSION, UNDERSTOOD,
                CLOCK);
        tracker = new RequestTracker(CLOCK);
        startIfAnnounced();
    }

    private static void startIfAnnounced() {
        if (handshake != null && handshake.state() == ClientHandshake.State.IDLE && wanted.getAsBoolean()
                && ClientPlayNetworking.canSend(CompanionPayload.TYPE)) {
            handshake.start(true).ifPresent(CompanionClient::send);
        }
    }

    /** Disconnect or a new connection: nothing survives. */
    private static void end() {
        boolean hadSession = session().isPresent();
        handshake = null;
        tracker = null;
        bucket = null;
        BACKOFF.reset();
        PENDING.clear();
        if (hadSession || !LISTENERS.isEmpty()) {
            LISTENERS.values().forEach(Listener::onSessionEnd);
        }
    }

    private static void tick() {
        if (handshake == null) {
            return;
        }
        if (handshake.state() == ClientHandshake.State.IDLE) { // state() also applies the handshake timeout
            startIfAnnounced(); // the consumer was enabled during this connection
        }
        if (tracker != null && tracker.pendingCount() > 0) {
            for (TargetKey expired : tracker.expire()) {
                LISTENERS.values().forEach(l -> l.onNoAnswer(expired, UNAVAILABLE_RETRY_MILLIS));
            }
        }
    }

    /** The negotiated session of the current connection, if any. */
    public static Optional<ClientSession> session() {
        return handshake == null ? Optional.empty() : handshake.session();
    }

    /** Marks what the player is looking at now, so late answers for anything else are recognized as stale. */
    public static void observe(TargetKey key) {
        if (tracker != null) {
            tracker.observe(key);
        }
    }

    /**
     * Sends one query for one capability, within the server's announced rate. Returns false (and sends nothing) when
     * there is no session, the capability was not negotiated, a BUSY wait is running, or the client-side budget is
     * spent.
     */
    public static boolean query(TargetKey key, NamespacedId capability, Revision known) {
        Optional<ClientSession> session = session();
        if (session.isEmpty() || session.get().sessionId() != key.sessionId() || tracker == null) {
            return false;
        }
        OptionalInt index = session.get().grantIndex(capability);
        if (index.isEmpty()) {
            return false;
        }
        if (!BACKOFF.allows(CLOCK.nanos())) {
            return false; // after BUSY: nothing until the wait ends, for any target
        }
        if (bucket == null) {
            bucket = new TokenBucket(session.get().limits().requestsPerSecond(), session.get().limits().burst(), CLOCK);
        }
        if (!bucket.tryAcquire()) {
            return false;
        }
        int id = tracker.issue(key);
        PENDING.put(id, capability);
        send(new Message.Query(id, key.dimension(), key.target(),
                List.of(new CapabilityQuery(index.getAsInt(), known))));
        return true;
    }

    private static void send(Message message) {
        if (ClientPlayNetworking.canSend(CompanionPayload.TYPE)) {
            ClientPlayNetworking.send(new CompanionPayload(Codec.encode(message, Direction.SERVERBOUND)));
        }
    }

    private static void receive(byte[] frame) {
        if (handshake == null) {
            return;
        }
        Message message;
        try {
            message = Codec.decode(frame, Direction.CLIENTBOUND);
        } catch (ProtocolException e) {
            LOGGER.debug("Ignored a malformed Unified Server frame: {}", e.reason());
            return;
        }
        switch (message) {
            case Message.Welcome welcome -> {
                handshake.receive(welcome);
                session().ifPresent(s -> LOGGER.info("Unified Server companion available (protocol {})",
                        s.protocol()));
            }
            case Message.VersionMismatch mismatch -> {
                handshake.receive(mismatch);
                LOGGER.info("Unified Server companion speaks protocol {}-{}; staying client-only",
                        mismatch.minProtocol(), mismatch.maxProtocol());
            }
            case Message.Result result -> {
                BACKOFF.onResult();
                RequestTracker.Match match = tracker.match(result.requestId());
                PENDING.remove(result.requestId());
                ClientSession session = session().orElse(null);
                if (match.kind() == RequestTracker.Match.Kind.UNKNOWN || session == null) {
                    return;
                }
                for (Answer answer : result.answers()) {
                    Listener listener = LISTENERS.get(session.capability(answer.grantIndex()));
                    if (listener != null) {
                        listener.onAnswer(match.key(), match.kind(), answer);
                    }
                }
            }
            case Message.Busy busy -> noAnswer(busy.requestId(),
                    BACKOFF.onBusy(busy.retryAfterMillis(), CLOCK.nanos()));
            case Message.Failure failure -> {
                if (failure.code() == FailureCode.NOT_NEGOTIATED) {
                    closeSession();
                } else if (failure.requestId() != 0) {
                    noAnswer(failure.requestId(), UNAVAILABLE_RETRY_MILLIS);
                }
            }
            case Message.Bye bye -> closeSession();
            default -> {
            }
        }
    }

    private static void noAnswer(int requestId, long retryMillis) {
        RequestTracker.Match match = tracker.match(requestId);
        NamespacedId capability = PENDING.remove(requestId);
        Listener listener = capability == null ? null : LISTENERS.get(capability);
        if (match.kind() != RequestTracker.Match.Kind.UNKNOWN && listener != null) {
            listener.onNoAnswer(match.key(), retryMillis);
        }
    }

    private static void closeSession() {
        if (handshake != null) {
            handshake.close();
        }
        if (tracker != null) {
            tracker.clear();
        }
        PENDING.clear();
        BACKOFF.reset();
        new ArrayList<>(LISTENERS.values()).forEach(Listener::onSessionEnd);
    }
}
