package unified.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.Message;
import unified.protocol.message.Message.SaAction;
import unified.protocol.message.Message.SaResult;
import unified.protocol.message.Message.SaState;
import unified.protocol.message.Message.SaStateRequest;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.CompanionEndpoint;
import unified.protocol.server.RateLimitedLog;
import unified.protocol.server.ShulkerDesk;
import unified.protocol.server.TargetChecks;
import unified.protocol.shulker.ShulkerAccessLimits;
import unified.protocol.shulker.ShulkerAmount;
import unified.protocol.shulker.ShulkerDetail;
import unified.protocol.shulker.ShulkerOp;
import unified.protocol.shulker.ShulkerStatus;

/**
 * SA2 Shulker Access desk through a real endpoint: independent negotiation, single-use tokens, request-id order,
 * replay without re-application, authorization before replay, rate limit, fault disabling, and session drops.
 */
class ShulkerDeskTest {
    @Test
    void expiryIncludesTick600AcrossSignedTickWrap() {
        int issued = Integer.MAX_VALUE - 300;
        assertFalse(ShulkerAccessLimits.expired(issued, issued + 599));
        assertTrue(ShulkerAccessLimits.expired(issued, issued + 600));
        assertTrue(ShulkerAccessLimits.expired(issued, issued + 601));
    }

    @Test
    void completionUsesHalfRangeOrderingAcrossWrap() {
        assertTrue(ShulkerAccessLimits.reached(0, 32767));
        assertFalse(ShulkerAccessLimits.reached(32767, 0));
        assertFalse(ShulkerAccessLimits.reached(16384, 0));
        assertTrue(ShulkerAccessLimits.reached(0, 0));
    }

    @Test
    void tokensAreBoundedAndCannotCrossPlayersOrRenegotiation() {
        endpoint.attachShulkerAccess(game);
        Player a = new Player();
        Player b = new Player();
        hello(a);
        hello(b);
        long oldest = token(a, 1);
        long latest = 0;
        for (int i = 2; i <= ShulkerDesk.MAX_TOKENS + 1; i++) latest = token(a, i);
        send(a, extract(ShulkerDesk.MAX_TOKENS + 2, oldest));
        assertEquals(ShulkerStatus.STALE, ((SaResult) a.last()).status());
        send(b, extract(1, latest));
        assertEquals(ShulkerStatus.STALE, ((SaResult) b.last()).status());
        hello(a);
        send(a, extract(1, latest));
        assertEquals(ShulkerStatus.STALE, ((SaResult) a.last()).status());
        assertEquals(0, game.applied);
    }

    private final FakeClock clock = new FakeClock();
    private long tick;
    private CompanionEndpoint<Player> endpoint;

    static final class Player {
        final UUID id = UUID.randomUUID();
        boolean allowed = true;
        final List<Message> received = new ArrayList<>();

        Message last() {
            return received.getLast();
        }
    }

    /** A fake game: a menu with a state id; every applied action bumps it and counts an application. */
    final class Game implements ShulkerDesk.Backend<Player> {
        boolean remote;
        boolean single;
        @Override public boolean observations() { return remote; }
        @Override public boolean singleTransfers() { return single; }
        boolean swaps;
        boolean spreading;
        boolean current = true;
        @Override public boolean current(Player p, Object binding) { return current; }
        int spreadsApplied;
        @Override public boolean playerSwaps() { return swaps; }
        @Override public boolean spreads() { return spreading; }

        @Override
        public ShulkerDesk.Outcome spread(Player p, Object binding, Message.SaSpread s) {
            if (s.stateId() != stateId || s.cursor() != cursor) {
                return ShulkerDesk.Outcome.refuse(ShulkerStatus.STALE, 0, stateId);
            }
            spreadsApplied++;
            return new ShulkerDesk.Outcome(ShulkerStatus.OK, 0, ++stateId, binding);
        }
        /** What other code does while the engine runs one action. */
        Runnable during = () -> { };
        int stateId = 100;
        int cursor = 0;
        int applied;
        /** SA4.1: server time each observation or write costs (advances the fake clock), 0 by default. */
        long costMillis;
        long costMicros;

        private void cost() {
            clock.set(clock.nanos() + costMillis * 1_000_000L + costMicros * 1_000L);
        }
        ShulkerStatus next = ShulkerStatus.OK;

        @Override
        public boolean allowed(Player p) {
            return p.allowed;
        }

        @Override
        public ShulkerDesk.Issue issue(Player p, SaStateRequest r) {
            cost();
            if (r.stateId() != stateId) {
                return ShulkerDesk.Issue.refuse(ShulkerStatus.STALE, 0, stateId);
            }
            return new ShulkerDesk.Issue(ShulkerStatus.OK, 0, stateId, "menu@" + r.containerId() + "/" + r.slot());
        }

        @Override
        public ShulkerDesk.Outcome apply(Player p, Object binding, SaAction a) {
            cost();
            during.run();
            assertTrue(binding instanceof String);
            if (a.stateId() != stateId || a.cursor() != cursor) {
                return ShulkerDesk.Outcome.refuse(ShulkerStatus.STALE, 0, stateId);
            }
            if (next == ShulkerStatus.FAULT) {
                return ShulkerDesk.Outcome.refuse(ShulkerStatus.FAULT, 0, ++stateId);
            }
            applied++;
            return new ShulkerDesk.Outcome(ShulkerStatus.OK, 0, ++stateId, binding);
        }
    }

    private final Game game = new Game();
    private final List<Player> online = new ArrayList<>();

    private final CompanionEndpoint.Platform<Player> platform = new CompanionEndpoint.Platform<>() {
        @Override
        public UUID id(Player p) {
            return p.id;
        }

        @Override
        public String name(Player p) {
            return "p";
        }

        @Override
        public TargetChecks checks(Player p) {
            return new PipelineTest.Checks();
        }

        @Override
        public Player online(UUID id) {
            return online.stream().filter(p -> p.id.equals(id)).findFirst().orElse(null);
        }

        @Override
        public void send(Player p, byte[] frame) {
            p.received.add(Codec.decode(frame, Direction.CLIENTBOUND));
        }
    };

    @BeforeEach
    void setUp() {
        endpoint = new CompanionEndpoint<>(CompanionConfig.defaults(), clock,
                new RateLimitedLog(new RateLimitedLog.Sink() {
                    @Override
                    public void warn(String line) {
                    }

                    @Override
                    public void info(String line) {
                    }
                }, false, clock), platform);
    }

    private void send(Player p, Message m) {
        endpoint.receive(p, Codec.encode(m, Direction.SERVERBOUND), tick++);
    }

    private Message.Welcome hello(Player p) {
        tick += CompanionEndpoint.HELLO_INTERVAL_TICKS;
        send(p, new Message.Hello(1, 1));
        return (Message.Welcome) p.last();
    }

    private static boolean grants(Message.Welcome w) {
        return w.grants().stream().anyMatch(g -> g.id().equals(Capabilities.SHULKER_ACCESS));
    }

    private long token(Player p, int requestId) {
        send(p, new SaStateRequest(requestId, 3, game.stateId, 12));
        SaState state = (SaState) p.last();
        assertEquals(ShulkerStatus.OK, state.status());
        return state.token();
    }

    private SaAction extract(int requestId, long token) {
        return new SaAction(requestId, token, 3, game.stateId, game.cursor, ShulkerOp.EXTRACT, 12, 0, 0,
                ShulkerAmount.ALL);
    }

    @Test
    void dedicatedRequiresExplicitSchemaTwoAndRevokesObservations() {
        game.remote = true;
        endpoint.attachShulkerAccess(game);
        Player p = new Player();
        var welcome = hello(p);
        int index = welcome.grants().indexOf(unified.protocol.negotiation.Extensions.OBSERVATION);
        assertTrue(index >= 0);
        send(p, new SaStateRequest(1, 3, 100, 12));
        assertEquals(ShulkerStatus.DENIED, ((SaState) p.last()).status());
        send(p, new Message.Schemas(List.of(new Message.SchemaSet(index, List.of(1)))));
        assertFalse(grants((Message.Welcome) p.last()));
        hello(p);
        send(p, new Message.Schemas(List.of(new Message.SchemaSet(index, List.of(2)))));
        long revision = token(p, 1);
        endpoint.invalidateObservations(p.id);
        send(p, extract(2, revision));
        assertEquals(ShulkerStatus.STALE, ((SaResult) p.last()).status());
        long fresh = token(p, 3);
        send(p, extract(4, fresh));
        assertEquals(ShulkerStatus.OK, ((SaResult) p.last()).status());
        p.allowed = false;
        send(p, extract(4, fresh));
        assertEquals(ShulkerStatus.DENIED, ((SaResult) p.last()).status());
        assertEquals(1, game.applied);
    }

    /**
     * TR1.1 (coverage): a listener that runs inside an operation and makes the same session send another frame. The
     * inner frame is refused before anything is read: nothing is applied twice and its token stays unused.
     */
    @Test
    void aFrameSentFromInsideAnOperationIsBusyAndKeepsItsToken() {
        endpoint.attachShulkerAccess(game);
        Player p = new Player();
        hello(p);
        long outer = token(p, 1);
        long inner = token(p, 2);
        List<ShulkerStatus> nested = new ArrayList<>();
        game.during = () -> {
            game.during = () -> { };
            send(p, extract(4, inner));
            nested.add(((SaResult) p.last()).status());
            send(p, new SaStateRequest(5, 3, game.stateId, 12));
            nested.add(((SaState) p.last()).status());
        };
        send(p, extract(3, outer));
        assertEquals(List.of(ShulkerStatus.BUSY, ShulkerStatus.BUSY), nested);
        assertEquals(ShulkerStatus.OK, ((SaResult) p.last()).status());
        assertEquals(1, game.applied);
        send(p, extract(4, inner));
        assertEquals(ShulkerStatus.OK, ((SaResult) p.last()).status(), "the refused frame spent nothing");
        assertEquals(2, game.applied);
    }

    /**
     * TR1.1 (coverage): the per-tick check of a dedicated server. A revision whose view changed, or whose player lost
     * the permission, dies at that tick: the view or permission coming back later never revives it.
     */
    @Test
    void aTickEndsRevisionsOfAChangedViewAndOfALostPermission() {
        game.remote = true;
        endpoint.attachShulkerAccess(game);
        Player p = new Player();
        online.add(p);
        int index = hello(p).grants().indexOf(unified.protocol.negotiation.Extensions.OBSERVATION);
        send(p, new Message.Schemas(List.of(new Message.SchemaSet(index, List.of(2)))));
        endpoint.tick();
        long kept = token(p, 1);
        endpoint.tick();
        send(p, extract(2, kept));
        assertEquals(ShulkerStatus.OK, ((SaResult) p.last()).status(), "an unchanged view keeps its revision");

        long changed = token(p, 3);
        game.current = false;
        endpoint.tick();
        game.current = true;
        send(p, extract(4, changed));
        assertEquals(ShulkerStatus.STALE, ((SaResult) p.last()).status());

        long revoked = token(p, 5);
        p.allowed = false;
        endpoint.tick();
        p.allowed = true;
        endpoint.tick();
        send(p, extract(6, revoked));
        assertEquals(ShulkerStatus.STALE, ((SaResult) p.last()).status());
        send(p, new SaStateRequest(5, 3, game.stateId, 12));
        assertEquals(ShulkerDetail.REQUEST_ID, ((SaState) p.last()).detail(), "nor is it answered from memory");
        assertEquals(1, game.applied);
    }

    /** REV-006: a repeated observation request is answered from memory only while what it described still holds. */
    @Test
    void aRepeatedObservationIsNotAnsweredFromMemoryOnceItsViewIsGone() {
        game.remote = true;
        endpoint.attachShulkerAccess(game);
        Player p = new Player();
        int index = hello(p).grants().indexOf(unified.protocol.negotiation.Extensions.OBSERVATION);
        send(p, new Message.Schemas(List.of(new Message.SchemaSet(index, List.of(2)))));
        long observed = token(p, 1);
        assertEquals(observed, token(p, 1), "still current: the same answer");
        game.current = false;
        send(p, new SaStateRequest(1, 3, game.stateId, 12));
        assertEquals(ShulkerStatus.STALE, ((SaState) p.last()).status(), "the view is gone");
        game.current = true;
        send(p, extract(2, observed));
        assertEquals(ShulkerStatus.OK, ((SaResult) p.last()).status());
        send(p, new SaStateRequest(1, 3, 100, 12));
        assertEquals(ShulkerStatus.STALE, ((SaState) p.last()).status(), "its token was used");
        assertEquals(1, game.applied);
    }

    @Test
    void offeredOnlyWhenAttachedAndOtherwiseMalformed() {
        Player p = new Player();
        assertFalse(grants(hello(p)));
        send(p, new SaStateRequest(1, 3, 100, 12));
        assertTrue(p.last() instanceof Message.Failure, "a frame of a capability that was not granted is malformed");
        endpoint.attachShulkerAccess(game);
        Player q = new Player();
        assertTrue(grants(hello(q)));
        assertTrue(CompanionEndpoint.offered(CompanionConfig.defaults(), false).stream()
                .noneMatch(g -> g.id().equals(Capabilities.SHULKER_ACCESS)), "never offered by default");
    }

    @Test
    void tokensAreSingleUseAndActionsReturnTheNewStateAndToken() {
        endpoint.attachShulkerAccess(game);
        Player p = new Player();
        hello(p);
        long t = token(p, 1);
        send(p, extract(2, t));
        SaResult ok = (SaResult) p.last();
        assertEquals(ShulkerStatus.OK, ok.status());
        assertEquals(101, ok.stateId());
        assertNotEquals(0, ok.token());
        assertNotEquals(t, ok.token());
        send(p, extract(3, t)); // the consumed token
        assertEquals(ShulkerStatus.STALE, ((SaResult) p.last()).status());
        assertEquals(1, game.applied);
        send(p, extract(4, ok.token()));
        assertEquals(ShulkerStatus.OK, ((SaResult) p.last()).status());
        assertEquals(2, game.applied);
    }

    @Test
    void aStaleObservationConsumesTheTokenAndWritesNothing() {
        endpoint.attachShulkerAccess(game);
        Player p = new Player();
        hello(p);
        long t = token(p, 1);
        game.stateId++; // a vanilla change the client has not seen
        send(p, new SaAction(2, t, 3, 100, 0, ShulkerOp.EXTRACT, 12, 0, 0, ShulkerAmount.ALL));
        assertEquals(ShulkerStatus.STALE, ((SaResult) p.last()).status());
        send(p, extract(3, t));
        assertEquals(ShulkerStatus.STALE, ((SaResult) p.last()).status(), "never reusable after a refusal");
        assertEquals(0, game.applied);
    }

    @Test
    void aDuplicateIsAnsweredFromMemoryAndNeverReapplied() {
        endpoint.attachShulkerAccess(game);
        Player p = new Player();
        hello(p);
        long t = token(p, 1);
        var original = extract(2, t);
        send(p, original);
        SaResult first = (SaResult) p.last();
        send(p, original);
        assertEquals(first, p.last());
        send(p, new SaAction(2, t, 3, 50, 9, ShulkerOp.EXTRACT, 12, 0, 0, ShulkerAmount.ALL));
        assertEquals(ShulkerStatus.INVALID, ((SaResult) p.last()).status());
        assertEquals(1, game.applied);
        send(p, extract(1, first.token()));
        assertEquals(ShulkerStatus.INVALID, ((SaResult) p.last()).status());
        assertEquals(1, game.applied);
    }

    @Test
    void lowerUnrememberedIdsAreInvalid() {
        endpoint.attachShulkerAccess(game);
        Player p = new Player();
        hello(p);
        for (int i = 1; i <= ShulkerAccessLimits.REMEMBERED + 2; i++) {
            send(p, new SaStateRequest(i, 3, game.stateId, 12));
        }
        send(p, new SaStateRequest(1, 3, game.stateId, 12));
        SaState s = (SaState) p.last();
        assertEquals(ShulkerStatus.INVALID, s.status());
        assertEquals(ShulkerDetail.REQUEST_ID, s.detail());
    }

    @Test
    void authorizationRunsBeforeAReplay() {
        endpoint.attachShulkerAccess(game);
        Player p = new Player();
        hello(p);
        long t = token(p, 1);
        send(p, extract(2, t));
        assertEquals(ShulkerStatus.OK, ((SaResult) p.last()).status());
        p.allowed = false;
        send(p, extract(2, t));
        SaResult replay = (SaResult) p.last();
        assertEquals(ShulkerStatus.DENIED, replay.status());
        assertEquals(0, replay.token(), "a replay never reveals a token to a player who lost access");
        assertEquals(1, game.applied);
    }

    @Test
    void aFaultDisablesTheSessionUntilANewHello() {
        endpoint.attachShulkerAccess(game);
        Player p = new Player();
        Message.Welcome w = hello(p);
        long t = token(p, 1);
        game.next = ShulkerStatus.FAULT;
        send(p, extract(2, t));
        assertEquals(ShulkerStatus.FAULT, ((SaResult) p.last()).status());
        assertTrue(endpoint.shulkerAccess().disabledForDevelopment(w.sessionId()));
        game.next = ShulkerStatus.OK;
        send(p, new SaStateRequest(3, 3, game.stateId, 12));
        assertEquals(ShulkerStatus.DENIED, ((SaState) p.last()).status());
        send(p, extract(2, t));
        assertEquals(ShulkerStatus.DENIED, ((SaResult) p.last()).status(), "replays too");
        hello(p);
        token(p, 1);
    }

    @Test
    void denialRemovesTokensAndFiltersTheOffer() {
        endpoint.attachShulkerAccess(game);
        Player p = new Player();
        p.allowed = false;
        assertFalse(grants(hello(p)));
        p.allowed = true;
        assertTrue(grants(hello(p)));
        long t = token(p, 1);
        p.allowed = false;
        send(p, extract(2, t));
        assertEquals(ShulkerStatus.DENIED, ((SaResult) p.last()).status());
        p.allowed = true;
        send(p, extract(3, t));
        assertEquals(ShulkerStatus.STALE, ((SaResult) p.last()).status());
        assertEquals(0, game.applied);
    }

    @Test
    void repeatedFramesConsumeBurstAndRefillAtTwentyPerSecond() {
        endpoint.attachShulkerAccess(game);
        Player p = new Player();
        hello(p);
        var frame = new SaStateRequest(1, 3, game.stateId, 12);
        for (int i = 0; i < 64; i++) send(p, frame);
        assertEquals(ShulkerStatus.OK, ((SaState) p.last()).status());
        clock.advanceMillis(49);
        send(p, frame);
        assertEquals(ShulkerStatus.BUSY, ((SaState) p.last()).status());
        clock.advanceMillis(1);
        send(p, frame);
        assertEquals(ShulkerStatus.OK, ((SaState) p.last()).status());
    }

    /**
     * SA4.1 BUSY contract, global budget: a frame over the tick's time budget is answered BUSY before it is read. The
     * write is not applied, the token is not used, and the same token still authorizes a new request later.
     */
    @Test
    void busyOverTheTickBudgetAppliesNothingAndKeepsTheToken() {
        endpoint.attachShulkerAccess(game);
        Player p = new Player();
        hello(p);
        long token = token(p, 1);
        game.costMillis = 2; // 2 ms per engine call: over Shulker Access's default 1500 µs per tick
        long sameTick = tick + 10;
        endpoint.receive(p, Codec.encode(new SaStateRequest(2, 3, game.stateId, 13), Direction.SERVERBOUND), sameTick);
        assertEquals(ShulkerStatus.OK, ((SaState) p.last()).status(), "the first frame of the tick is admitted");
        endpoint.receive(p, Codec.encode(extract(3, token), Direction.SERVERBOUND), sameTick);
        assertEquals(new SaResult(3, ShulkerStatus.BUSY, 0, 0, 0), p.last(), "over the tick budget: BUSY");
        assertEquals(0, game.applied, "nothing applied on BUSY");
        int before = game.stateId;
        endpoint.receive(p, Codec.encode(extract(4, token), Direction.SERVERBOUND), sameTick + 1);
        assertEquals(ShulkerStatus.OK, ((SaResult) p.last()).status(), "the token BUSY did not use still works");
        assertEquals(1, game.applied);
        assertEquals(before + 1, game.stateId);
    }

    /**
     * SA4.1 [Approved 2026-12-20, PO]: with Shulker Access's own 1500 µs budget, two players' typical frames (about
     * 0.6 ms each, as measured) share a tick, where the former 500 µs admitted only the first. The budget is checked
     * before a frame starts: the frame that crosses it still completes, and only later frames that tick are BUSY.
     */
    @Test
    void twoPlayersTypicalFramesShareATickUnderTheDefaultBudget() {
        endpoint.attachShulkerAccess(game);
        Player a = new Player();
        Player b = new Player();
        hello(a);
        hello(b);
        game.costMicros = 600;
        long sameTick = tick + 10;
        endpoint.receive(a, Codec.encode(new SaStateRequest(2, 3, game.stateId, 13), Direction.SERVERBOUND), sameTick);
        endpoint.receive(b, Codec.encode(new SaStateRequest(2, 3, game.stateId, 13), Direction.SERVERBOUND), sameTick);
        assertEquals(ShulkerStatus.OK, ((SaState) a.last()).status());
        assertEquals(ShulkerStatus.OK, ((SaState) b.last()).status(), "the second player's frame shares the tick");
        endpoint.receive(a, Codec.encode(new SaStateRequest(3, 3, game.stateId, 13), Direction.SERVERBOUND), sameTick);
        assertEquals(ShulkerStatus.OK, ((SaState) a.last()).status(), "1.2 ms spent: still under 1.5 ms");
        endpoint.receive(b, Codec.encode(new SaStateRequest(3, 3, game.stateId, 13), Direction.SERVERBOUND), sameTick);
        assertEquals(ShulkerStatus.BUSY, ((SaState) b.last()).status(), "1.8 ms spent: BUSY until the next tick");

        // The former value, set explicitly: one frame per tick, as measured in SA4.1.
        endpoint.reconfigure(unified.protocol.server.ConfigKey.SHULKER_ACCESS_TICK_MICROS.with(
                CompanionConfig.defaults(), 500));
        long next = sameTick + 5;
        endpoint.receive(a, Codec.encode(new SaStateRequest(4, 3, game.stateId, 13), Direction.SERVERBOUND), next);
        endpoint.receive(b, Codec.encode(new SaStateRequest(4, 3, game.stateId, 13), Direction.SERVERBOUND), next);
        assertEquals(ShulkerStatus.OK, ((SaState) a.last()).status());
        assertEquals(ShulkerStatus.BUSY, ((SaState) b.last()).status(), "an explicit 500 µs is respected");
    }

    /** SA4.1 BUSY contract, the session's own rate: BUSY before the token is taken; the token stays usable. */
    @Test
    void busyFromTheSessionRateAppliesNothingAndKeepsTheToken() {
        endpoint.attachShulkerAccess(game);
        Player p = new Player();
        hello(p);
        long token = token(p, 1);
        int id = 2;
        // Observations of a state that is not the current one: refused STALE, no token issued (none evicted).
        for (; id <= ShulkerAccessLimits.BURST; id++) send(p, new SaStateRequest(id, 3, game.stateId - 1, 13));
        send(p, extract(id, token));
        assertEquals(new SaResult(id, ShulkerStatus.BUSY, 0, 0, 0), p.last());
        assertEquals(0, game.applied);
        clock.advanceMillis(50);
        send(p, extract(id + 1, token));
        assertEquals(ShulkerStatus.OK, ((SaResult) p.last()).status());
        assertEquals(1, game.applied, "applied once, by the request after BUSY");
    }

    @Test
    void theBucketAnswersBusyWithoutRemembering() {
        endpoint.attachShulkerAccess(game);
        Player p = new Player();
        hello(p);
        int id = 1;
        for (; id <= ShulkerAccessLimits.BURST; id++) {
            send(p, new SaStateRequest(id, 3, game.stateId, 12));
            assertEquals(ShulkerStatus.OK, ((SaState) p.last()).status());
        }
        send(p, new SaStateRequest(id, 3, game.stateId, 12));
        assertEquals(ShulkerStatus.BUSY, ((SaState) p.last()).status());
        clock.advanceMillis(1000);
        send(p, new SaStateRequest(id, 3, game.stateId, 12));
        assertEquals(ShulkerStatus.OK, ((SaState) p.last()).status(), "BUSY is not remembered");
    }

    @Test
    void detachingAnswersUnavailableAndDisconnectForgetsTokens() {
        endpoint.attachShulkerAccess(game);
        Player p = new Player();
        hello(p);
        long t = token(p, 1);
        endpoint.disconnect(p.id);
        hello(p);
        send(p, extract(2, t));
        assertEquals(ShulkerStatus.STALE, ((SaResult) p.last()).status());
        endpoint.attachShulkerAccess(null);
        send(p, new SaStateRequest(3, 3, game.stateId, 12));
        assertEquals(ShulkerStatus.UNAVAILABLE, ((SaState) p.last()).status());
    }

    // ---- SA3.4 single-item transfers (Q-SA33-1) ----

    private SaAction one(int requestId, long token) {
        return new SaAction(requestId, token, 3, game.stateId, game.cursor, ShulkerOp.QUICK_MOVE_OUT, 12, 4, 40,
                ShulkerAmount.ONE);
    }

    private int index(Message.Welcome w, unified.protocol.NamespacedId id) {
        for (int i = 0; i < w.grants().size(); i++) {
            if (w.grants().get(i).id().equals(id)) return i;
        }
        return -1;
    }

    @Test
    void singleTransfersNeedTheEnginesSupportAndAnExplicitDeclaration() {
        game.single = true;
        endpoint.attachShulkerAccess(game);
        Player p = new Player();
        var welcome = hello(p);
        int single = index(welcome, Capabilities.SHULKER_SINGLE_TRANSFER);
        assertTrue(single >= 0 && grants(welcome), "offered beside Shulker Access");
        // An older client ignores the unknown id and never declares it: a single transfer is refused, the token
        // consumed, nothing applied; its ordinary operations keep working.
        long first = token(p, 10);
        send(p, one(11, first));
        assertEquals(ShulkerStatus.INVALID, ((SaResult) p.last()).status());
        assertEquals(ShulkerDetail.OP, ((SaResult) p.last()).detail());
        send(p, extract(12, first));
        assertEquals(ShulkerStatus.STALE, ((SaResult) p.last()).status(), "the refused frame consumed its token");
        long t = token(p, 13);
        send(p, extract(14, t));
        assertEquals(ShulkerStatus.OK, ((SaResult) p.last()).status());
        assertEquals(1, game.applied);
        // A client that declares it (with Shulker Access) may use it.
        Player q = new Player();
        welcome = hello(q);
        int access = index(welcome, Capabilities.SHULKER_ACCESS);
        single = index(welcome, Capabilities.SHULKER_SINGLE_TRANSFER);
        send(q, new Message.Schemas(List.of(new Message.SchemaSet(access, List.of(1)),
                new Message.SchemaSet(single, List.of(1)))));
        assertTrue(index((Message.Welcome) q.last(), Capabilities.SHULKER_SINGLE_TRANSFER) >= 0);
        send(q, one(2, token(q, 1)));
        assertEquals(ShulkerStatus.OK, ((SaResult) q.last()).status());
        assertEquals(2, game.applied);
    }

    @Test
    void singleTransfersAreNeverOfferedOrAppliedWithoutEngineSupport() {
        endpoint.attachShulkerAccess(game);
        Player p = new Player();
        var welcome = hello(p);
        assertEquals(-1, index(welcome, Capabilities.SHULKER_SINGLE_TRANSFER));
        send(p, new Message.Schemas(List.of(new Message.SchemaSet(index(welcome, Capabilities.SHULKER_ACCESS),
                List.of(1)))));
        send(p, one(2, token(p, 1)));
        assertEquals(ShulkerStatus.INVALID, ((SaResult) p.last()).status());
        assertEquals(0, game.applied);
        assertTrue(CompanionEndpoint.offered(CompanionConfig.defaults(), true, true).stream()
                .noneMatch(g -> g.id().equals(Capabilities.SHULKER_SINGLE_TRANSFER)), "only with an engine that has it");
    }

    @Test
    void singleTransferFramesKeepStrictFields() {
        long t = 7;
        // Valid: out names a destination; in names a source and an inner slot or the first fitting one.
        new SaAction(1, t, 3, 1, 0, ShulkerOp.QUICK_MOVE_OUT, 12, 4, 40, ShulkerAmount.ONE);
        new SaAction(1, t, 3, 1, 0, ShulkerOp.QUICK_MOVE_IN, 12, 4, 40, ShulkerAmount.ONE);
        new SaAction(1, t, 3, 1, 0, ShulkerOp.QUICK_MOVE_IN, 12, ShulkerAccessLimits.AUTO_SLOT, 40, ShulkerAmount.ONE);
        for (Runnable bad : List.<Runnable>of(
                () -> new SaAction(1, t, 3, 1, 0, ShulkerOp.QUICK_MOVE_OUT, 12, 4, 0, ShulkerAmount.ONE),
                () -> new SaAction(1, t, 3, 1, 0, ShulkerOp.QUICK_MOVE_OUT, 12, 4, 12, ShulkerAmount.ONE),
                () -> new SaAction(1, t, 3, 1, 0, ShulkerOp.QUICK_MOVE_OUT, 12, ShulkerAccessLimits.AUTO_SLOT, 40,
                        ShulkerAmount.ONE),
                () -> new SaAction(1, t, 3, 1, 0, ShulkerOp.QUICK_MOVE_IN, 12, 4, 12, ShulkerAmount.ONE),
                () -> new SaAction(1, t, 3, 1, 0, ShulkerOp.QUICK_MOVE_IN, 12, 4, 40, ShulkerAmount.ALL),
                () -> new SaAction(1, t, 3, 1, 0, ShulkerOp.QUICK_MOVE_OUT, 12, 4, 40, ShulkerAmount.HALF),
                () -> new SaAction(1, t, 3, 1, 0, ShulkerOp.EXTRACT, 12, 4, 0, ShulkerAmount.ONE),
                () -> new SaAction(1, t, 3, 1, 0, ShulkerOp.SWAP, 12, 4, 40, ShulkerAmount.ONE))) {
            org.junit.jupiter.api.Assertions.assertThrows(ProtocolException.class, bad::run);
        }
        SaAction a = new SaAction(9, t, 3, 1, 5, ShulkerOp.QUICK_MOVE_OUT, 12, 4, 40, ShulkerAmount.ONE);
        assertEquals(a, Codec.decode(Codec.encode(a, Direction.SERVERBOUND), Direction.SERVERBOUND));
    }

    // ---- SA3.5 swaps and the atomic even split (Q-SA34-2) ----

    private SaAction swap(int requestId, long token) {
        return new SaAction(requestId, token, 3, game.stateId, game.cursor, ShulkerOp.SWAP_PLAYER, 12, 4, 40,
                ShulkerAmount.ALL);
    }

    private Message.SaSpread spread(int requestId, long token) {
        return new Message.SaSpread(requestId, token, 3, game.stateId, game.cursor, 12, 0b11, List.of(30, 31));
    }

    /** Declares Shulker Access schema 1 and {@code extra} (each schema 1) for {@code p}. */
    private void declare(Player p, Message.Welcome welcome, unified.protocol.NamespacedId... extra) {
        List<Message.SchemaSet> sets = new ArrayList<>();
        sets.add(new Message.SchemaSet(index(welcome, Capabilities.SHULKER_ACCESS), List.of(1)));
        for (var id : extra) {
            sets.add(new Message.SchemaSet(index(welcome, id), List.of(1)));
        }
        send(p, new Message.Schemas(sets));
    }

    @Test
    void swapsAndSpreadsAreNegotiatedEachOnItsOwn() {
        game.swaps = true;
        game.spreading = true;
        game.single = true;
        endpoint.attachShulkerAccess(game);
        // An SA3.4 client declares single transfers only: its operations work, the new ones are refused unapplied.
        Player older = new Player();
        var welcome = hello(older);
        assertTrue(index(welcome, Capabilities.SHULKER_PLAYER_SWAP) >= 0);
        assertTrue(index(welcome, Capabilities.SHULKER_SPREAD) >= 0);
        declare(older, welcome, Capabilities.SHULKER_SINGLE_TRANSFER);
        send(older, swap(2, token(older, 1)));
        assertEquals(ShulkerDetail.OP, ((SaResult) older.last()).detail());
        send(older, spread(4, token(older, 3)));
        assertEquals(ShulkerStatus.INVALID, ((SaResult) older.last()).status());
        assertEquals(ShulkerDetail.OP, ((SaResult) older.last()).detail());
        send(older, one(6, token(older, 5)));
        assertEquals(ShulkerStatus.OK, ((SaResult) older.last()).status());
        assertEquals(1, game.applied);
        assertEquals(0, game.spreadsApplied);
        // Swaps alone: spreads stay refused.
        Player swapper = new Player();
        welcome = hello(swapper);
        declare(swapper, welcome, Capabilities.SHULKER_PLAYER_SWAP);
        send(swapper, swap(2, token(swapper, 1)));
        assertEquals(ShulkerStatus.OK, ((SaResult) swapper.last()).status());
        long t = token(swapper, 3);
        send(swapper, spread(4, t));
        assertEquals(ShulkerDetail.OP, ((SaResult) swapper.last()).detail());
        send(swapper, extract(5, t));
        assertEquals(ShulkerStatus.STALE, ((SaResult) swapper.last()).status(), "the refused spread consumed its token");
        assertEquals(2, game.applied);
        // Spreads alone: swaps stay refused; an identical spread replays its answer and never applies twice.
        Player spreader = new Player();
        welcome = hello(spreader);
        declare(spreader, welcome, Capabilities.SHULKER_SPREAD);
        send(spreader, swap(2, token(spreader, 1)));
        assertEquals(ShulkerDetail.OP, ((SaResult) spreader.last()).detail());
        var frame = spread(4, token(spreader, 3));
        send(spreader, frame);
        assertEquals(ShulkerStatus.OK, ((SaResult) spreader.last()).status());
        Message answer = spreader.last();
        send(spreader, frame);
        assertEquals(answer, spreader.last());
        assertEquals(1, game.spreadsApplied);
        // A stale spread is refused STALE; a lower request id is INVALID REQUEST_ID.
        long stale = token(spreader, 5);
        game.stateId++;
        send(spreader, new Message.SaSpread(6, stale, 3, game.stateId - 1, game.cursor, 12, 0b1, List.of(30)));
        assertEquals(ShulkerStatus.STALE, ((SaResult) spreader.last()).status());
        send(spreader, new Message.SaSpread(3, 99, 3, game.stateId, game.cursor, 12, 0b1, List.of(30)));
        assertEquals(ShulkerDetail.REQUEST_ID, ((SaResult) spreader.last()).detail());
        assertEquals(1, game.spreadsApplied);
    }

    @Test
    void swapsAndSpreadsAreNeverOfferedOrAppliedWithoutEngineSupport() {
        endpoint.attachShulkerAccess(game);
        Player p = new Player();
        var welcome = hello(p);
        assertEquals(-1, index(welcome, Capabilities.SHULKER_PLAYER_SWAP));
        assertEquals(-1, index(welcome, Capabilities.SHULKER_SPREAD));
        declare(p, welcome);
        send(p, swap(2, token(p, 1)));
        assertEquals(ShulkerDetail.OP, ((SaResult) p.last()).detail());
        send(p, spread(4, token(p, 3)));
        assertEquals(ShulkerDetail.OP, ((SaResult) p.last()).detail());
        assertEquals(0, game.applied);
        assertEquals(0, game.spreadsApplied);
    }

    @Test
    void spreadFramesAreBusyAndUnavailableLikeActions() {
        var frame = new Message.SaSpread(9, 5, 3, 1, 0, 12, 0b1, List.of(30));
        assertEquals(new SaResult(9, ShulkerStatus.BUSY, 0, 0, 0), ShulkerDesk.busy(frame));
        var bytes = Codec.encode(frame, Direction.SERVERBOUND);
        assertTrue(bytes.length <= 1 + 5 + 8 + 1 + 5 + 4 + 1 + 4 + 1 + ShulkerAccessLimits.MAX_SPREAD_PLAYERS);
        assertEquals(frame, Codec.decode(bytes, Direction.SERVERBOUND));
    }
}
