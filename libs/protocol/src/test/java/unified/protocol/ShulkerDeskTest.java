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
        int stateId = 100;
        int cursor = 0;
        int applied;
        ShulkerStatus next = ShulkerStatus.OK;

        @Override
        public boolean allowed(Player p) {
            return p.allowed;
        }

        @Override
        public ShulkerDesk.Issue issue(Player p, SaStateRequest r) {
            if (r.stateId() != stateId) {
                return ShulkerDesk.Issue.refuse(ShulkerStatus.STALE, 0, stateId);
            }
            return new ShulkerDesk.Issue(ShulkerStatus.OK, 0, stateId, "menu@" + r.containerId() + "/" + r.slot());
        }

        @Override
        public ShulkerDesk.Outcome apply(Player p, Object binding, SaAction a) {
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
        send(p, extract(2, t));
        SaResult first = (SaResult) p.last();
        send(p, new SaAction(2, t, 3, 50, 9, ShulkerOp.EXTRACT, 12, 0, 0, ShulkerAmount.ALL));
        assertEquals(first, p.last());
        assertEquals(1, game.applied);
        send(p, extract(1, first.token())); // lower and remembered: the STATE answer, not an application
        assertTrue(p.last() instanceof SaState);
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
}
