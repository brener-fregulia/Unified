package unified.protocol.server;

import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.function.Function;
import unified.protocol.MonotonicClock;
import unified.protocol.ProtocolLimits;
import unified.protocol.capability.EntityOwner;
import unified.protocol.capability.ShulkerBoxSummary;
import unified.protocol.capability.TrialSpawnerCooldown;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.Grant;
import unified.protocol.message.Message;
import unified.protocol.message.MessageType;
import unified.protocol.message.ServerLimits;
import unified.protocol.negotiation.Negotiation;
import unified.protocol.negotiation.ServerOffer;
import unified.protocol.server.ServerInbound.Inbound;

/**
 * The server half of the protocol for one running server, shared by every platform adapter (Fabric since SC2, Paper
 * since SC4): early admission (SC3.1, Q-SC13), the HELLO throttle, negotiation, sessions, the query pipeline,
 * counters and rate-limited logging. The adapter owns the transport, the player identity (always the server's own
 * connection, never anything from a frame), the tick counter and the live-world {@link TargetChecks}.
 *
 * <p>Holds state only for players who completed a handshake, plus the tick of each online player's last HELLO; every
 * other player costs nothing. The adapter calls {@link #disconnect} when a player leaves and drops the endpoint when
 * the server stops or the plugin is disabled. Server thread only: no locks.
 */
public final class CompanionEndpoint<P> {
    /** Counters for tests and diagnostics; never persisted. */
    public record Stats(long queries, long answered, long busy, long ignored, long dropped, long malformed,
            long providerFailures, long processedNanos) {
    }

    /** What diagnostics may show of a negotiated session: never its id, payloads or the player's queries. */
    public record SessionView(int protocol, List<Grant> grants) {
    }

    /**
     * The adapter's view of its players ({@code P}: Fabric's {@code ServerPlayer}, Paper's {@code Player}), one instance
     * per endpoint, so handling a frame allocates nothing before admission. {@link #checks} is called only for an
     * admitted query and {@link #name} only for a warning that is actually written.
     */
    public interface Platform<P> {
        /** The server's own identity of the connection, never anything taken from a frame. */
        UUID id(P player);

        String name(P player);

        TargetChecks checks(P player);

        /** Sends one clientbound frame to this player only. */
        void send(P player, byte[] frame);

        /**
         * The online player with this id, or {@code null}; used only for frames that answer nothing a player sent
         * ({@code OFFER_CHANGED}, SC9.2). The default finds nobody, so such frames are simply not sent.
         */
        default P online(UUID id) {
            return null;
        }
    }

    /** At most one answered HELLO per player per second (20 ticks). */
    public static final int HELLO_INTERVAL_TICKS = 20;
    private static final int HELLO = MessageType.HELLO.code();

    private ServerOffer offer;
    private Admission admission;
    private final MonotonicClock clock;
    private final RateLimitedLog log;
    private final Platform<P> platform;
    private final SplittableRandom sessionIds = new SplittableRandom();
    private final Map<UUID, ServerSession> participants = new HashMap<>();
    /** Tick of each player's last answered HELLO; removed on disconnect, so bounded by online players. */
    private final Map<UUID, Long> helloTicks = new HashMap<>();
    private long queries, answered, busy, ignored, dropped, malformed, providerFailures, processedNanos;
    private ValidationStep lastStep;
    /** SC9.2: administration, when the platform supplies it ({@link #attachAdmin}). */
    private AdminDesk<P> admin;
    /** SA2: Shulker Access, when the platform attaches it ({@link #attachShulkerAccess}). */
    private ShulkerDesk<P> shulker;
    private CompanionConfig config;
    private boolean offerChangedPending;

    public CompanionEndpoint(CompanionConfig config, MonotonicClock clock, RateLimitedLog log, Platform<P> platform) {
        this.config = config;
        this.offer = offer(config, false, false);
        this.admission = admission(config, clock);
        this.clock = clock;
        this.log = log;
        this.platform = platform;
    }

    private ServerOffer offer(CompanionConfig config, boolean admin) {
        if (shulker != null) {
            boolean observations = shulker.backend().observations();
            List<Grant> grants = new ArrayList<>(offered(config, admin, !observations));
            if (observations) {
                grants.add(unified.protocol.negotiation.Extensions.OBSERVATION);
            }
            if (shulker.backend().singleTransfers()) {
                // SA3.4: beside Shulker Access only; older clients ignore the unknown id (V1 E3).
                grants.add(unified.protocol.negotiation.Extensions.SHULKER_SINGLE_TRANSFER);
            }
            if (shulker.backend().playerSwaps()) {
                grants.add(unified.protocol.negotiation.Extensions.SHULKER_PLAYER_SWAP); // SA3.5, on its own
            }
            if (shulker.backend().spreads()) {
                grants.add(unified.protocol.negotiation.Extensions.SHULKER_SPREAD); // SA3.5, on its own
            }
            return new ServerOffer(ProtocolLimits.PROTOCOL_VERSION, ProtocolLimits.PROTOCOL_VERSION, grants,
                    new ServerLimits(config.requestsPerSecond(), config.burst(), ProtocolLimits.MAX_QUERY_ITEMS));
        }
        return offer(config, admin, false);
    }

    private static ServerOffer offer(CompanionConfig config, boolean admin, boolean shulkerAccess) {
        return new ServerOffer(ProtocolLimits.PROTOCOL_VERSION, ProtocolLimits.PROTOCOL_VERSION,
                offered(config, admin, shulkerAccess),
                new ServerLimits(config.requestsPerSecond(), config.burst(), ProtocolLimits.MAX_QUERY_ITEMS));
    }

    /**
     * The WELCOME grants: the enabled providers ({@link #grants}), then the SC9.2 extension capabilities
     * {@code unified:offer_changed} and {@code unified:schemas}, and {@code unified:admin} when administration is
     * attached. Older clients ignore the extension ids (V1 E3).
     */
    public static List<Grant> offered(CompanionConfig config, boolean admin) {
        return offered(config, admin, false);
    }

    /** SA2: as {@link #offered(CompanionConfig, boolean)}, plus {@code unified:shulker_access} when attached. */
    public static List<Grant> offered(CompanionConfig config, boolean admin, boolean shulkerAccess) {
        List<Grant> grants = new ArrayList<>(grants(config));
        grants.add(unified.protocol.negotiation.Extensions.OFFER_CHANGED);
        grants.add(unified.protocol.negotiation.Extensions.SCHEMAS);
        if (admin) {
            grants.add(unified.protocol.negotiation.Extensions.ADMIN);
        }
        if (shulkerAccess) {
            grants.add(unified.protocol.negotiation.Extensions.SHULKER_ACCESS);
        }
        return List.copyOf(grants);
    }

    /**
     * Attaches administration (SC9.2): {@code unified:admin} is offered from the next WELCOME, and open sessions that
     * declared {@code unified:offer_changed} are told. {@code null} detaches it.
     */
    public void attachAdmin(AdminDesk.Backend<P> backend) {
        admin = backend == null ? null : new AdminDesk<>(backend);
        changeOffer(offer(config, admin != null));
    }

    public AdminDesk<P> admin() {
        return admin;
    }

    /**
     * SA2: attaches Shulker Access; {@code unified:shulker_access} is offered from the next WELCOME. {@code null}
     * detaches it and forgets every token. Who is offered it is the platform's decision: the integrated host attaches
     * it only for its owner's endpoint, and {@link ShulkerDesk.Backend#allowed} is checked on every frame.
     */
    public void attachShulkerAccess(ShulkerDesk.Backend<P> backend) {
        if (shulker != null) {
            shulker.clear();
        }
        shulker = backend == null ? null : new ShulkerDesk<>(backend, clock);
        changeOffer(offer(config, admin != null));
    }

    public void invalidateObservations(UUID player) {
        ServerSession session = participants.get(player);
        if (session != null && shulker != null) shulker.invalidate(session.id());
    }

    /**
     * SA4.1 [Approved 2026-12-19, PO]: the player's Shulker Access as it is <em>now</em>, read from live state when the
     * command runs: what this connection negotiated, the provider setting, the platform runtime, the current
     * permission and the session's own state, then the effective result. The negotiated grant is a connection-time
     * fact and never stands for the current permission. Null when the player has no session.
     *
     * @param permission the platform's live permission check, or null where it does not apply (integrated host)
     * @param runtimeProblem why the platform could not attach Shulker Access although it is requested, or null
     */
    List<String> accessReport(UUID player, Boolean permission, String runtimeProblem) {
        ServerSession session = participants.get(player);
        if (session == null) return null;
        ShulkerDesk<P> desk = shulker;
        boolean granted = session.granted(unified.protocol.Capabilities.SHULKER_ACCESS);
        boolean declared = session.declared(unified.protocol.Capabilities.SHULKER_ACCESS);
        boolean observations = desk != null && desk.backend().observations();
        boolean negotiated = granted && (!observations || declared);
        boolean provider = config.enabled() && config.shulkerAccess();
        P online = platform.online(player);
        Boolean allowed = desk == null || online == null ? null : desk.backend().allowed(online);
        boolean stopped = desk != null && desk.stopped(session.id());
        String reason;
        if (!provider) reason = "the provider is off (providers.shulker_access)";
        else if (runtimeProblem != null) reason = "not attached on this server: " + runtimeProblem;
        else if (desk == null) reason = "not attached on this server";
        else if (Boolean.FALSE.equals(permission) || Boolean.FALSE.equals(allowed)) reason = "not permitted now";
        else if (!negotiated) reason = "not negotiated on this connection (a new grant takes effect when the client "
                + "negotiates again, normally at its next connection)";
        else if (stopped) reason = "stopped for this session after a FAULT, until the player reconnects";
        else reason = null;
        List<String> out = new ArrayList<>();
        out.add("Shulker Access now: " + (reason == null ? "available" : "unavailable, " + reason));
        if (!provider && !granted && desk == null) return out; // off and never negotiated: nothing more to say
        out.add("  Negotiated at connection: " + (!granted ? "not granted"
                : observations && !declared ? "granted, but the client did not declare it (older client)" : "granted"));
        out.add("  Provider: " + (provider ? "on" : "off"));
        out.add("  Runtime: " + (desk != null ? "attached" : runtimeProblem != null ? "not attached, " + runtimeProblem
                : "not attached"));
        out.add("  Permission now: " + (permission == null ? (allowed == null ? "not checked" : allowed ? "yes" : "no")
                : permission ? "yes" : "no"));
        out.add("  Session: " + (desk == null ? "no Shulker Access state"
                : (stopped ? "stopped after a FAULT; " : "") + desk.counters(session.id())));
        return out;
    }

    public ShulkerDesk<P> shulkerAccess() {
        return shulker;
    }

    private static Admission admission(CompanionConfig config, MonotonicClock clock) {
        return new Admission(new RequestBudget(config.requestsPerTick()),
                new TimeBudget(config.maxTickMicros() * 1_000L),
                new TimeBudget(config.shulkerAccessTickMicros() * 1_000L), clock);
    }

    /**
     * Applies a configuration changed live (SC9.1), on the server thread between frames: new WELCOMEs offer its
     * capabilities and limits; a negotiated grant it no longer offers is answered {@code UNSUPPORTED} from the next
     * query; every open session gets a bucket with its player limits (when they changed); the global budgets and the
     * rejection log follow at once. Sessions stay open; sessions that declared {@code unified:offer_changed} (SC9.2)
     * are told when the grants or the advertised limits change and renegotiate, while plain V1 sessions see newly
     * enabled capabilities and new limits only at their next negotiation (reconnect).
     */
    public void reconfigure(CompanionConfig config) {
        if (shulker != null && shulker.backend().observations()) {
            participants.values().forEach(session -> shulker.invalidate(session.id()));
        }
        ServerLimits before = offer.limits();
        this.config = config;
        changeOffer(offer(config, admin != null));
        admission = admission(config, clock);
        log.rejections(config.logRejections());
        if (before.requestsPerSecond() != config.requestsPerSecond() || before.burst() != config.burst()) {
            for (ServerSession session : participants.values()) {
                session.limits(config.requestsPerSecond(), config.burst(), clock);
            }
        }
    }

    /**
     * Replaces the offer; when its grants or its advertised limits changed (SC9.2-D12 as corrected 2026-12-14), every
     * session that declared {@code unified:offer_changed} gets
     * {@code OFFER_CHANGED} now, or within a second if it got one less than a second ago (SC9.2, §5.2).
     */
    private void changeOffer(ServerOffer next) {
        boolean changed = offer == null || !offer.enabled().equals(next.enabled())
                || !offer.limits().equals(next.limits());
        offer = next;
        if (!changed) {
            return;
        }
        long now = clock.nanos();
        for (Map.Entry<UUID, ServerSession> entry : participants.entrySet()) {
            ServerSession session = entry.getValue();
            if (session.declared(unified.protocol.Capabilities.OFFER_CHANGED)) {
                if (session.offerChangedNow(now)) {
                    offerChanged(entry.getKey());
                } else {
                    offerChangedPending = true;
                }
            }
        }
    }

    /**
     * Once per server tick (cheap when nothing is pending): sends the {@code OFFER_CHANGED} frames deferred by the
     * one-per-second pacing.
     */
    public void tick() {
        if (shulker != null && shulker.backend().observations()) {
            participants.forEach((id, session) -> {
                P player = platform.online(id);
                boolean allowed = player != null && shulker.backend().allowed(player);
                if (session.accessChanged(allowed)) {
                    shulker.invalidate(session.id());
                    if (session.declared(unified.protocol.Capabilities.OFFER_CHANGED)) {
                        if (session.offerChangedNow(clock.nanos())) offerChanged(id);
                        else offerChangedPending = true;
                    }
                }
                if (allowed && session.declared(unified.protocol.Capabilities.SHULKER_ACCESS)) {
                    shulker.refresh(session.id(), player);
                }
            });
        }
        if (!offerChangedPending) {
            return;
        }
        long now = clock.nanos();
        boolean still = false;
        for (Map.Entry<UUID, ServerSession> entry : participants.entrySet()) {
            ServerSession session = entry.getValue();
            if (session.offerChangedDue(now)) {
                offerChanged(entry.getKey());
            }
            still |= session.offerChangedPending();
        }
        offerChangedPending = still;
    }

    /**
     * Sends {@code OFFER_CHANGED} and lets the HELLO it invites through the one-HELLO-per-second throttle: the throttle
     * counts ticks, the pacing counts time, and a renegotiation the server asked for must not be dropped.
     */
    private void offerChanged(UUID id) {
        helloTicks.remove(id);
        sendOut(id, new Message.OfferChanged());
    }

    private void sendOut(UUID id, Message message) {
        P player = platform.online(id);
        if (player != null) {
            send(player, message);
        }
    }

    /**
     * Ends every session with a {@code BYE} (the companion was disabled live, SC9.1): the client stops asking and stays
     * client-only until its next connection. {@code online} maps a session's player id to the online player, or
     * {@code null} when gone; then the state is dropped as by {@link #clear}.
     */
    public void byeAll(Function<UUID, P> online) {
        byte[] bye = Codec.encode(new Message.Bye(), Direction.CLIENTBOUND);
        for (UUID id : List.copyOf(participants.keySet())) {
            P player = online.apply(id);
            if (player != null) {
                platform.send(player, bye);
            }
        }
        clear();
    }

    /** The capabilities {@code config} enables, in the order a WELCOME lists them. */
    public static List<Grant> grants(CompanionConfig config) {
        List<Grant> grants = new ArrayList<>(2);
        if (config.trialSpawnerCooldown()) {
            grants.add(TrialSpawnerCooldown.GRANT);
        }
        if (config.shulkerSummary()) {
            grants.add(ShulkerBoxSummary.GRANT);
        }
        if (config.entityOwner()) {
            grants.add(EntityOwner.GRANT);
        }
        if (config.blockProgress()) {
            grants.add(unified.protocol.capability.BlockProgress.GRANT);
        }
        if (config.entityTimers()) {
            grants.add(unified.protocol.capability.EntityTimers.GRANT);
        }
        return List.copyOf(grants);
    }

    /**
     * Handles one serverbound frame from {@code player} during server tick {@code tick}. Admission runs first, on the
     * first byte only; only admitted frames are decoded, and their whole cost is charged to the time budget.
     */
    public void receive(P player, byte[] frame, long tick) {
        UUID id = platform.id(player);
        ServerSession session = participants.get(id);
        switch (admission.admit(session, frame, tick)) {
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
                    send(player, new Message.Busy(requestId, admission.retryMillis()));
                } else {
                    dropped++;
                }
                log.rejection(ValidationStep.RATE_LIMIT);
                return;
            }
            case ADMIN_BUSY -> {
                // SC9.2: over the server's budgets; decoded (at most 256 bytes) only to echo its id in BUSY.
                busy++;
                try {
                    Message decoded = Codec.decode(frame, Direction.SERVERBOUND);
                    if (decoded instanceof Message.AdminRequest request
                            && session.granted(unified.protocol.Capabilities.ADMIN)) {
                        send(player, AdminDesk.busy(request));
                    } else if ((decoded instanceof Message.SaAction || decoded instanceof Message.SaStateRequest
                            || decoded instanceof Message.SaSpread)
                            && session.granted(unified.protocol.Capabilities.SHULKER_ACCESS)) {
                        send(player, ShulkerDesk.busy(decoded));
                    }
                } catch (unified.protocol.ProtocolException e) {
                    dropped++;
                }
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
        long profiled = SaProfile.start();
        try {
            process(player, id, session, frame);
        } finally {
            long spent = clock.nanos() - started;
            processedNanos += spent;
            admission.charge(tick, spent, frame);
            if (SaProfile.ENABLED && frame.length > 0 && Admission.shulkerFrame(frame[0] & 0xFF)) {
                SaProfile.end(SaProfile.Section.FRAME, profiled);
            }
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

    private void process(P player, UUID id, ServerSession session, byte[] frame) {
        long decoding = SaProfile.start();
        Inbound inbound = ServerInbound.classify(session, frame);
        if (inbound instanceof Inbound.ShulkerReceived) SaProfile.end(SaProfile.Section.DECODE, decoding);
        switch (inbound) {
            case Inbound.Ignored ignoredFrame -> ignored++;
            case Inbound.Malformed bad -> {
                malformed++;
                send(player, bad.reply());
                if (bad.closeSession()) {
                    dropSession(participants.remove(id));
                    log.warn("Closed the Unified Server session of {} after repeated malformed frames", platform.name(player));
                } else {
                    admission.quietAfterFailure(session);
                }
            }
            case Inbound.HelloReceived hello -> {
                ServerOffer personal = shulker != null && !shulker.backend().allowed(player)
                        ? offer(config, admin != null, false) : offer;
                Message answer = Negotiation.answer(hello.hello(), personal, nextSessionId());
                dropSession(participants.get(id)); // a new HELLO forgets the old session's tokens
                if (answer instanceof Message.Welcome welcome) {
                    participants.put(id, ServerSession.open(welcome, clock));
                } else {
                    participants.remove(id);
                }
                send(player, answer);
            }
            case Inbound.ByeReceived bye -> dropSession(participants.remove(id));
            case Inbound.SchemasReceived schemas -> {
                if (!session.acceptSchemas()) {
                    ignored++; // at most one SCHEMAS after each WELCOME
                    return;
                }
                session.regrant(negotiateSchemas(session, schemas.schemas()));
                send(player, new Message.Welcome(session.protocol(), session.id(), session.grants(), offer.limits()));
            }
            case Inbound.AdminReceived request -> {
                Message.AdminResult result = admin == null
                        ? Message.AdminResult.of(request.request().requestId(), request.request().op().code(),
                                unified.protocol.admin.AdminStatus.UNSUPPORTED_OPERATION, 0)
                        : admin.answer(session, player, id, platform.name(player), request.request(), clock.nanos(),
                                () -> AdminDesk.counters(stats(), participants.size()));
                send(player, result);
            }
            case Inbound.ShulkerReceived frameIn -> {
                ShulkerDesk<P> desk = shulker;
                if (desk == null) {
                    send(player, ShulkerDesk.refuseUnavailable(frameIn.message()));
                } else {
                    long answering = SaProfile.start();
                    Message answer = desk.answer(session, player, frameIn.message());
                    SaProfile.end(SaProfile.Section.ANSWER, answering);
                    long sending = SaProfile.start();
                    send(player, answer);
                    SaProfile.end(SaProfile.Section.SEND, sending);
                }
            }
            case Inbound.QueryReceived query -> {
                queries++;
                QueryPipeline.Outcome outcome = QueryPipeline.answerAdmitted(session, query.query(), platform.checks(player),
                        offer.enabled());
                lastStep = outcome.step();
                if (outcome.reply() instanceof Message.Result) {
                    answered++;
                }
                if (outcome.providerFailures() > 0) {
                    providerFailures += outcome.providerFailures();
                    log.warn("A Unified Server provider failed while answering {}; it answered unavailable",
                            platform.name(player));
                }
                if (outcome.reply() != null) {
                    send(player, outcome.reply());
                }
                log.rejection(outcome.step());
            }
        }
    }

    /**
     * SC9.2 §5.2: for each listed grant, the highest schema both sides read (this server reads exactly the schema it
     * offers); a listed grant with no common schema is omitted; listing an extension declares that the client uses it.
     */
    private List<Grant> negotiateSchemas(ServerSession session, Message.Schemas schemas) {
        Map<Integer, List<Integer>> listed = new HashMap<>();
        for (Message.SchemaSet set : schemas.sets()) {
            listed.put(set.grantIndex(), set.schemas());
        }
        List<Grant> next = new ArrayList<>();
        for (int i = 0; i < session.grants().size(); i++) {
            Grant grant = session.grants().get(i);
            List<Integer> readable = listed.get(i);
            if (readable == null) {
                next.add(grant);
                continue;
            }
            int common = supportedSchema(grant.id());
            if (common == 0 || !readable.contains(common)) {
                continue; // no common schema: omitted
            }
            if (unified.protocol.negotiation.Extensions.isExtension(grant.id())) {
                session.declare(grant.id());
            }
            next.add(new Grant(grant.id(), common, grant.kind()));
        }
        return next;
    }

    /** The schema this server reads for an id it offers now, or 0. */
    private int supportedSchema(unified.protocol.NamespacedId id) {
        for (Grant grant : offer.enabled()) {
            if (grant.id().equals(id)) {
                return grant.schema();
            }
        }
        return 0;
    }

    private void dropSession(ServerSession session) {
        if (session != null && shulker != null) {
            shulker.drop(session.id());
        }
    }

    private void send(P player, Message message) {
        platform.send(player, Codec.encode(message, Direction.CLIENTBOUND));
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
        dropSession(participants.remove(player));
        helloTicks.remove(player);
    }

    /** Drops everything (server stop, plugin disable). */
    public void clear() {
        if (shulker != null) {
            shulker.clear();
        }
        participants.clear();
        helloTicks.clear();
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

    /** The player's negotiated session (protocol and grants only), or {@code null} when there is none. */
    public SessionView session(UUID player) {
        ServerSession session = participants.get(player);
        return session == null ? null : new SessionView(session.protocol(), session.grants());
    }

    /**
     * Whether a HELLO from this player was handled since the player joined: kept until the player leaves, so with no
     * {@link #session} it means the negotiation was refused or the session ended (BYE, malformed frames).
     */
    public boolean helloSeen(UUID player) {
        return helloTicks.containsKey(player);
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
