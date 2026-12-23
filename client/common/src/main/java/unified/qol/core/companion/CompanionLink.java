package unified.qol.core.companion;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.BooleanSupplier;
import org.slf4j.Logger;
import unified.protocol.Capabilities;
import unified.protocol.MonotonicClock;
import unified.protocol.admin.AdminOp;
import unified.protocol.negotiation.Extensions;
import unified.protocol.NamespacedId;
import unified.protocol.ProtocolException;
import unified.protocol.ProtocolLimits;
import unified.protocol.Revision;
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

/**
 * One connection's companion state on the client, without Minecraft or Fabric types: handshake, request tracking, the
 * client-side rate limit, BUSY backoff and dispatch of answers. {@link CompanionClient} owns one per connection and
 * supplies the {@link Transport}. Client thread only.
 *
 * <p>Two rules fixed by SC8.1 (BUG-SC8-01):
 * <ul>
 *   <li><b>HELLO is sent from {@link #tick()} only</b>, never while the connection is being set up. Fabric handles the
 *       server's {@code minecraft:register} on the network thread, so the channel can look sendable while the client's
 *       own registration has not been sent yet; Fabric sends it right after the JOIN callbacks. A HELLO sent from JOIN
 *       reached Paper before the client's registration, and Paper silently drops plugin messages on channels the
 *       client has not registered, so the WELCOME was lost while the server kept a session.</li>
 *   <li><b>A request counts as dispatched only when the transport took it.</b> If the channel is not sendable, or
 *       sending throws, nothing is tracked, no token is spent and the caller hears {@code false}.</li>
 * </ul>
 */
final class CompanionLink {
    /** How frames leave the client. */
    interface Transport {
        /** Whether the server announced the channel (the only condition under which a frame may be sent). */
        boolean canSend();

        /** Sends one encoded serverbound frame; may throw if the connection is gone. */
        void send(byte[] frame);
    }

    static final long UNAVAILABLE_RETRY_MILLIS = 5_000;

    private final Transport transport;
    private final MonotonicClock clock;
    private final Map<NamespacedId, CompanionClient.Listener> listeners;
    private final BooleanSupplier wanted;
    private final Logger logger;
    private final ClientHandshake handshake;
    private final RequestTracker tracker;
    /** Capabilities of each pending request id (several when batched), bounded like the tracker's pending ids. */
    private final Map<Integer, List<NamespacedId>> pending = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, List<NamespacedId>> eldest) {
            return size() > 2 * ProtocolLimits.MAX_PENDING_REQUESTS;
        }
    };
    /** BUSY backoff for the whole connection (the server drops a session's frames until its hint has passed). */
    private final RetryBackoff backoff = new RetryBackoff();
    private TokenBucket bucket;
    private boolean awaitingLogged;
    private long hellosSent;
    private long queriesSent;
    static final int ADMIN_RESULTS_KEPT = 16;
    private final java.util.ArrayDeque<Message.AdminResult> adminResults = new java.util.ArrayDeque<>();
    private int adminRequestId;
    private long offerChanges;
    /** SC9.3: where admin results go (the Unified Server Settings model); null when nobody listens. */
    private java.util.function.Consumer<Message.AdminResult> adminSink;
    /** SA2: where Shulker Access answers go (the client coordinator); null when nobody listens. */
    private java.util.function.Consumer<Message> shulkerSink;
    /** SC9.3: the companion's protocol range after a VERSION_MISMATCH, else null. */
    private int[] mismatch;
    /** SC9.3: the companion ended the session with BYE (turned off or stopping). */
    private boolean endedByServer;

    /** Which client this link negotiates as: this build, or (development tests only) an older one (SA3.4). */
    enum Peer { CURRENT, SA3_4, SA3_3, SCHEMA_1 }

    /** Development only, read when a link is created: the next connections negotiate as this peer. */
    static Peer peer = Peer.CURRENT;

    CompanionLink(Transport transport, MonotonicClock clock, Map<NamespacedId, Integer> understood,
            Map<NamespacedId, CompanionClient.Listener> listeners, BooleanSupplier wanted, Logger logger) {
        this.transport = transport;
        this.clock = clock;
        this.listeners = listeners;
        this.wanted = wanted;
        this.logger = logger;
        Map<NamespacedId, Integer> withExtensions = new java.util.HashMap<>(understood);
        for (NamespacedId extension : Extensions.IDS) {
            withExtensions.put(extension, extension.equals(Capabilities.SHULKER_ACCESS)
                    ? Extensions.OBSERVATION_SCHEMA : Extensions.SCHEMA);
        }
        if (peer != Peer.CURRENT) {
            // Development only: an older client, which never knew swaps and the even split (SA3.4), single-item
            // transfers (SA3.3) or schema 2 (SA2).
            withExtensions.remove(Capabilities.SHULKER_PLAYER_SWAP);
            withExtensions.remove(Capabilities.SHULKER_SPREAD);
            if (peer != Peer.SA3_4) withExtensions.remove(Capabilities.SHULKER_SINGLE_TRANSFER);
            if (peer == Peer.SCHEMA_1) withExtensions.put(Capabilities.SHULKER_ACCESS, Extensions.SCHEMA);
        }
        this.handshake = new ClientHandshake(ProtocolLimits.PROTOCOL_VERSION, ProtocolLimits.PROTOCOL_VERSION,
                withExtensions, clock);
        this.tracker = new RequestTracker(clock);
    }

    /** Once per client tick: starts the handshake when wanted and announced, and expires pending requests. */
    void tick() {
        ClientHandshake.State state = handshake.state(); // also applies the handshake timeout
        if (state == ClientHandshake.State.IDLE && wanted.getAsBoolean() && transport.canSend()) {
            Optional<Message.Hello> hello = handshake.start(true);
            if (hello.isPresent()) {
                if (send(hello.get())) {
                    hellosSent++;
                    awaitingLogged = false;
                } else {
                    handshake.reset(); // not sent: try again on a later tick
                }
            }
        } else if (state == ClientHandshake.State.ABSENT && hellosSent > 0 && !awaitingLogged
                && handshake.session().isEmpty()) {
            awaitingLogged = true;
            logger.info("Unified Server companion did not complete the handshake; client-only for this connection");
        }
        if (tracker.pendingCount() > 0) {
            for (TargetKey expired : tracker.expire()) {
                listeners.values().forEach(l -> l.onNoAnswer(expired, UNAVAILABLE_RETRY_MILLIS));
            }
        }
    }

    Optional<ClientSession> session() {
        return handshake.session();
    }

    ClientHandshake.State state() {
        return handshake.state();
    }

    void observe(TargetKey key) {
        tracker.observe(key);
    }

    /**
     * Sends one query for one capability, within the server's announced rate. Returns false, and records nothing,
     * when there is no session, the capability was not negotiated, a BUSY wait is running, the client-side budget is
     * spent, or the transport cannot or did not send it.
     */
    boolean query(TargetKey key, NamespacedId capability, Revision known) {
        return query(key, List.of(capability), List.of(known));
    }

    /**
     * Sends one QUERY for several capabilities of the same target (TI-E1 batching: owner and timers of one entity).
     * One request id, one rate token; each answer still goes to its own capability's listener. All or nothing: if any
     * capability was not negotiated, nothing is sent.
     */
    boolean query(TargetKey key, List<NamespacedId> capabilities, List<Revision> known) {
        Optional<ClientSession> session = session();
        if (session.isEmpty() || session.get().sessionId() != key.sessionId() || capabilities.isEmpty()) {
            return false;
        }
        List<CapabilityQuery> items = new ArrayList<>();
        for (int i = 0; i < capabilities.size(); i++) {
            OptionalInt index = session.get().grantIndex(capabilities.get(i));
            if (index.isEmpty()) {
                return false;
            }
            items.add(new CapabilityQuery(index.getAsInt(), known.get(i)));
        }
        if (!backoff.allows(clock.nanos()) || !transport.canSend()) {
            return false; // after BUSY: nothing until the wait ends, for any target
        }
        if (bucket == null) {
            bucket = new TokenBucket(session.get().limits().requestsPerSecond(), session.get().limits().burst(), clock);
        }
        if (!bucket.tryAcquire()) {
            return false;
        }
        int id = tracker.issue(key);
        if (!send(new Message.Query(id, key.dimension(), key.target(), items))) {
            tracker.match(id); // forget it: a request the transport did not take is never pending
            return false;
        }
        pending.put(id, List.copyOf(capabilities));
        queriesSent++;
        return true;
    }

    private boolean send(Message message) {
        if (!transport.canSend()) {
            return false;
        }
        try {
            transport.send(Codec.encode(message, Direction.SERVERBOUND));
            return true;
        } catch (RuntimeException e) {
            logger.debug("Unified Server frame not sent: {}", e.toString());
            return false;
        }
    }

    void receive(byte[] frame) {
        Message message;
        try {
            message = Codec.decode(frame, Direction.CLIENTBOUND);
        } catch (ProtocolException e) {
            logger.debug("Ignored a malformed Unified Server frame: {}", e.reason());
            return;
        }
        switch (message) {
            case Message.Welcome welcome -> {
                boolean regrant = session().map(s -> s.sessionId() == welcome.sessionId()).orElse(false);
                handshake.receive(welcome);
                if (!regrant) {
                    // A new session may announce new limits (SC9.2-D12): pace by them, not by the old bucket.
                    bucket = null;
                    endedByServer = false;
                    session().ifPresent(s -> {
                        logger.info("Unified Server companion available (protocol {})", s.protocol());
                        declareExtensions(s);
                    });
                }
            }
            case Message.OfferChanged changed -> {
                // SC9.2: the server's capabilities changed; negotiate again (HELLO on the next tick).
                if (session().isPresent()) {
                    closeSession();
                    handshake.reset();
                    offerChanges++;
                }
            }
            case Message.AdminResult result -> {
                if (adminResults.size() == ADMIN_RESULTS_KEPT) {
                    adminResults.removeFirst();
                }
                adminResults.addLast(result);
                // Delivered even after the session ended: a late result is the server's evidence of an outcome.
                if (adminSink != null) {
                    adminSink.accept(result);
                }
            }
            case Message.SaState state -> {
                if (shulkerSink != null) {
                    shulkerSink.accept(state);
                }
            }
            case Message.SaResult result -> {
                // Delivered even after the session ended: an outcome is evidence the client must not guess.
                if (shulkerSink != null) {
                    shulkerSink.accept(result);
                }
            }
            case Message.VersionMismatch mismatch -> {
                handshake.receive(mismatch);
                this.mismatch = new int[] {mismatch.minProtocol(), mismatch.maxProtocol()};
                logger.info("Unified Server companion speaks protocol {}-{}; staying client-only",
                        mismatch.minProtocol(), mismatch.maxProtocol());
            }
            case Message.Result result -> {
                backoff.onResult();
                RequestTracker.Match match = tracker.match(result.requestId());
                pending.remove(result.requestId());
                ClientSession session = session().orElse(null);
                if (match.kind() == RequestTracker.Match.Kind.UNKNOWN || session == null) {
                    return;
                }
                for (Answer answer : result.answers()) {
                    CompanionClient.Listener listener = listeners.get(session.capability(answer.grantIndex()));
                    if (listener != null) {
                        listener.onAnswer(match.key(), match.kind(), answer);
                    }
                }
            }
            case Message.Busy busy -> noAnswer(busy.requestId(), backoff.onBusy(busy.retryAfterMillis(), clock.nanos()));
            case Message.Failure failure -> {
                if (failure.code() == FailureCode.NOT_NEGOTIATED) {
                    closeSession();
                } else if (failure.requestId() != 0) {
                    noAnswer(failure.requestId(), UNAVAILABLE_RETRY_MILLIS);
                }
            }
            case Message.Bye bye -> {
                endedByServer = session().isPresent();
                closeSession();
            }
            default -> {
            }
        }
    }

    /**
     * SC9.2 §5.2: when the server granted {@code unified:schemas}, one SCHEMAS frame declares the extensions this
     * client uses ({@code unified:offer_changed}, and {@code unified:admin} when granted); the server answers with a
     * WELCOME for the same session. Old servers never grant it, so nothing extra is sent to them.
     */
    private void declareExtensions(ClientSession session) {
        if (!session.supports(Capabilities.SCHEMAS)) {
            return;
        }
        List<Message.SchemaSet> sets = new ArrayList<>();
        for (NamespacedId extension : List.of(Capabilities.OFFER_CHANGED, Capabilities.ADMIN,
                Capabilities.SHULKER_ACCESS, Capabilities.SHULKER_SINGLE_TRANSFER, Capabilities.SHULKER_PLAYER_SWAP,
                Capabilities.SHULKER_SPREAD)) {
            session.grantIndex(extension).ifPresent(i -> sets.add(new Message.SchemaSet(i,
                    List.of(extension.equals(Capabilities.SHULKER_ACCESS) && session.observations()
                            ? Extensions.OBSERVATION_SCHEMA : Extensions.SCHEMA))));
        }
        if (!sets.isEmpty()) {
            send(new Message.Schemas(sets));
        }
    }

    /**
     * SC9.2: sends one typed administration request, if {@code unified:admin} was granted. Returns its request id, or
     * 0 when nothing was sent. Results arrive in {@link #adminResults()} and the {@link #adminSink}.
     */
    int admin(AdminOp op) {
        Optional<ClientSession> session = session();
        if (session.isEmpty() || !session.get().supports(Capabilities.ADMIN)) {
            return 0;
        }
        int id = ++adminRequestId;
        return send(new Message.AdminRequest(id, op)) ? id : 0;
    }

    /** The last administration results received, oldest first. */
    List<Message.AdminResult> adminResults() {
        return List.copyOf(adminResults);
    }

    void shulkerSink(java.util.function.Consumer<Message> sink) {
        this.shulkerSink = sink;
    }

    /** SA2: sends one Shulker Access frame if {@code unified:shulker_access} was granted; false when not sent. */
    boolean shulker(Message frame) {
        ClientSession session = session().orElse(null);
        return session != null && session.supports(Capabilities.SHULKER_ACCESS) && send(frame);
    }

    void adminSink(java.util.function.Consumer<Message.AdminResult> sink) {
        this.adminSink = sink;
    }

    /** The companion's protocol range after a VERSION_MISMATCH on this connection, else null. */
    int[] mismatch() {
        return mismatch == null ? null : mismatch.clone();
    }

    /** Whether the companion ended this connection's session with BYE. */
    boolean endedByServer() {
        return endedByServer && session().isEmpty();
    }

    /** Whether a HELLO was ever sent on this connection. */
    boolean contacted() {
        return hellosSent > 0;
    }

    /** OFFER_CHANGED frames that restarted negotiation on this connection. */
    long offerChanges() {
        return offerChanges;
    }

    private void noAnswer(int requestId, long retryMillis) {
        RequestTracker.Match match = tracker.match(requestId);
        List<NamespacedId> capabilities = pending.remove(requestId);
        if (match.kind() == RequestTracker.Match.Kind.UNKNOWN || capabilities == null) {
            return;
        }
        for (NamespacedId capability : capabilities) {
            CompanionClient.Listener listener = listeners.get(capability);
            if (listener != null) {
                listener.onNoAnswer(match.key(), retryMillis);
            }
        }
    }

    /** BYE or NOT_NEGOTIATED: client-only until the next connection. */
    void closeSession() {
        handshake.close();
        bucket = null;
        tracker.clear();
        pending.clear();
        backoff.reset();
        new ArrayList<>(listeners.values()).forEach(CompanionClient.Listener::onSessionEnd);
    }

    int pendingCount() {
        return tracker.pendingCount();
    }

    /** HELLO frames handed to the transport on this connection (control traffic). */
    long hellosSent() {
        return hellosSent;
    }

    /** QUERY frames handed to the transport on this connection (Target Info data traffic). */
    long queriesSent() {
        return queriesSent;
    }
}
