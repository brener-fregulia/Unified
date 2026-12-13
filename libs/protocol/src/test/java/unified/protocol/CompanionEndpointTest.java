package unified.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import unified.protocol.capability.TrialSpawnerCooldown;
import unified.protocol.message.CapabilityQuery;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.FailureCode;
import unified.protocol.message.Message;
import unified.protocol.message.Status;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.CompanionEndpoint;
import unified.protocol.server.RateLimitedLog;
import unified.protocol.server.TargetChecks;
import unified.protocol.server.ValidationStep;

/**
 * The receive loop every adapter runs (Fabric since SC2, Paper since SC4), driven with fake players and a manual clock:
 * negotiation, answers, early drops, HELLO throttle, flood bounds, malformed sessions, cleanup and identity.
 */
class CompanionEndpointTest {
    static final List<unified.protocol.message.Grant> EXTENSIONS = List.of(
            unified.protocol.negotiation.Extensions.OFFER_CHANGED, unified.protocol.negotiation.Extensions.SCHEMAS);

    private final FakeClock clock = new FakeClock();
    private final List<String> log = new ArrayList<>();
    private long tick;

    /** The test platform: a {@link Player} carries everything itself. */
    private static final CompanionEndpoint.Platform<Player> PLAYERS = new CompanionEndpoint.Platform<>() {
        @Override
        public UUID id(Player p) {
            return p.id;
        }

        @Override
        public String name(Player p) {
            return "Alex";
        }

        @Override
        public TargetChecks checks(Player p) {
            p.checksCreated++;
            return p.checks;
        }

        @Override
        public void send(Player p, byte[] frame) {
            p.received.add(Codec.decode(frame, Direction.CLIENTBOUND));
        }
    };

    private CompanionEndpoint<Player> endpoint(CompanionConfig config) {
        return new CompanionEndpoint<>(config, clock, new RateLimitedLog(new RateLimitedLog.Sink() {
            @Override
            public void warn(String line) {
                log.add(line);
            }

            @Override
            public void info(String line) {
                log.add(line);
            }
        }, false, clock), PLAYERS);
    }

    private CompanionEndpoint<Player> endpoint() {
        return endpoint(new CompanionConfig(true, true, false, 4, 8, 64, 5_000, false));
    }

    /** A player as an adapter sees it: server-side identity, received frames and live-world checks. */
    static final class Player {
        final UUID id = UUID.randomUUID();
        final List<Message> received = new ArrayList<>();
        final PipelineTest.Checks checks = new PipelineTest.Checks();
        int checksCreated;

        Message last() {
            return received.getLast();
        }
    }

    private static byte[] hello() {
        return Codec.encode(new Message.Hello(1, 1), Direction.SERVERBOUND);
    }

    private static byte[] query(int id) {
        return Codec.encode(new Message.Query(id, PipelineTest.OVERWORLD, PipelineTest.SPAWNER,
                List.of(new CapabilityQuery(0, Revision.NONE))), Direction.SERVERBOUND);
    }

    private void negotiate(CompanionEndpoint<Player> e, Player p) {
        e.receive(p, hello(), tick);
        assertInstanceOf(Message.Welcome.class, p.last());
    }

    @Test
    void negotiatesAndAnswersThroughTheAdaptersChecks() {
        CompanionEndpoint<Player> e = endpoint();
        Player p = new Player();
        negotiate(e, p);
        Message.Welcome welcome = (Message.Welcome) p.last();
        assertEquals(List.of(TrialSpawnerCooldown.GRANT, unified.protocol.capability.EntityOwner.GRANT,
                unified.protocol.capability.BlockProgress.GRANT, unified.protocol.capability.EntityTimers.GRANT,
                unified.protocol.negotiation.Extensions.OFFER_CHANGED, unified.protocol.negotiation.Extensions.SCHEMAS),
                welcome.grants());
        e.receive(p, query(1), tick);
        Message.Result result = assertInstanceOf(Message.Result.class, p.last());
        assertEquals(Status.OK, result.answers().getFirst().status());
        assertEquals(1, p.checksCreated);
        assertEquals(1, e.stats().answered());
    }

    @Test
    void aDisabledProviderIsNotOfferedAndItsIndexIsUnsupported() {
        CompanionEndpoint<Player> e = endpoint(new CompanionConfig(true, false, false, 4, 8, 64, 5_000, false, false, false, false, false));
        Player p = new Player();
        negotiate(e, p);
        assertEquals(EXTENSIONS, ((Message.Welcome) p.last()).grants(), "no provider; the extensions only");
        e.receive(p, query(1), tick);
        assertEquals(Status.UNSUPPORTED,
                assertInstanceOf(Message.Result.class, p.last()).answers().getFirst().status());
        assertFalse(p.checks.calls.contains(ValidationStep.TARGET_TYPE), "the block is not even read");
        assertFalse(p.checks.calls.contains(ValidationStep.EXTRACTION), "nor any provider data");
    }

    @Test
    void playersWithoutASessionCostNothingAndGetNothing() {
        CompanionEndpoint<Player> e = endpoint();
        Player vanilla = new Player();
        for (byte[] frame : List.of(query(1), new byte[0], new byte[] {0x55}, new byte[300],
                Codec.encode(new Message.Bye(), Direction.SERVERBOUND))) {
            e.receive(vanilla, frame, tick);
        }
        assertEquals(List.of(), vanilla.received);
        assertEquals(0, vanilla.checksCreated);
        assertEquals(0, e.sessionCount());
        assertEquals(0, e.helloEntries());
        assertEquals(5, e.stats().ignored());
    }

    @Test
    void repeatedHandshakesAreAnsweredOncePerSecond() {
        CompanionEndpoint<Player> e = endpoint();
        Player p = new Player();
        for (int i = 0; i < 20; i++) {
            e.receive(p, hello(), tick + i);
        }
        assertEquals(1, p.received.size());
        e.receive(p, hello(), tick + CompanionEndpoint.HELLO_INTERVAL_TICKS);
        assertEquals(2, p.received.size());
        assertEquals(1, e.sessionCount());
    }

    @Test
    void aFloodGetsOneBusyPerWindowAndNoWorldAccess() {
        CompanionEndpoint<Player> e = endpoint();
        Player p = new Player();
        negotiate(e, p);
        for (int i = 1; i <= 10_000; i++) {
            e.receive(p, query(i), tick);
        }
        long busy = p.received.stream().filter(m -> m instanceof Message.Busy).count();
        assertEquals(1, busy);
        assertEquals(8, p.checksCreated, "only the burst reached the world checks");
        assertEquals(9_991, e.stats().dropped());
        clock.advanceMillis(250);
        e.receive(p, query(20_000), tick + 5);
        assertInstanceOf(Message.Result.class, p.last(), "answered again once the hint has passed");
    }

    @Test
    void oneFloodingPlayerDoesNotSilenceAnother() {
        CompanionEndpoint<Player> e = endpoint();
        Player abuser = new Player();
        Player other = new Player();
        negotiate(e, abuser);
        negotiate(e, other);
        for (int i = 1; i <= 1_000; i++) {
            e.receive(abuser, query(i), tick);
        }
        e.receive(other, query(1), tick);
        assertInstanceOf(Message.Result.class, other.last());
    }

    @Test
    void malformedFramesQuietTheSessionThenCloseItWithoutTouchingOthers() {
        CompanionEndpoint<Player> e = endpoint();
        Player p = new Player();
        negotiate(e, p);
        e.receive(p, new byte[] {0x55}, tick);
        assertEquals(FailureCode.MALFORMED, assertInstanceOf(Message.Failure.class, p.last()).code());
        int before = p.received.size();
        e.receive(p, new byte[] {0x55}, tick);
        assertEquals(before, p.received.size(), "quiet for 250 ms");
        for (int i = 0; i < ProtocolLimits.MAX_MALFORMED_FRAMES; i++) {
            clock.advanceMillis(250);
            e.receive(p, new byte[] {0x55}, tick);
        }
        assertFalse(e.hasSession(p.id));
        assertEquals(1, log.size(), "one rate-limited warning");
        assertTrue(log.getFirst().contains("Alex"));
    }

    @Test
    void disconnectAndClearDropEveryTrace() {
        CompanionEndpoint<Player> e = endpoint();
        Player a = new Player();
        Player b = new Player();
        negotiate(e, a);
        negotiate(e, b);
        e.disconnect(a.id);
        assertFalse(e.hasSession(a.id));
        assertEquals(1, e.helloEntries());
        e.receive(a, hello(), tick);
        assertInstanceOf(Message.Welcome.class, a.last(), "a reconnect negotiates at once");
        e.clear();
        assertEquals(0, e.sessionCount());
        assertEquals(0, e.helloEntries());
    }

    @Test
    void identityIsTheAdaptersNotTheFrames() {
        CompanionEndpoint<Player> e = endpoint();
        Player a = new Player();
        Player b = new Player();
        negotiate(e, a);
        long sessionOfA = ((Message.Welcome) a.last()).sessionId();
        e.receive(b, query(1), tick);
        assertEquals(List.of(), b.received, "a's session id or requests mean nothing to b's connection");
        assertTrue(sessionOfA != 0);
    }

    @Test
    void aFailingProviderAnswersUnavailableAndWarnsOnce() {
        CompanionEndpoint<Player> e = endpoint();
        Player p = new Player();
        p.checks.failure = new IllegalStateException("boom");
        negotiate(e, p);
        e.receive(p, query(1), tick);
        e.receive(p, query(2), tick);
        assertEquals(Status.UNAVAILABLE,
                assertInstanceOf(Message.Result.class, p.last()).answers().getFirst().status());
        assertEquals(2, e.stats().providerFailures());
        assertEquals(1, log.size());
        assertFalse(log.getFirst().contains("boom"), "no provider data or exception text in the log");
    }

    // SC9.1: live configuration.

    @Test
    void aProviderDisabledLiveIsAnsweredUnsupportedAndCanReturn() {
        CompanionEndpoint<Player> e = endpoint();
        Player p = new Player();
        negotiate(e, p);
        e.receive(p, query(1), tick);
        assertEquals(Status.OK, ((Message.Result) p.last()).answers().getFirst().status());

        e.reconfigure(new CompanionConfig(true, false, false, 4, 8, 64, 5_000, false, false, false, false, false));
        clock.advanceMillis(1_000);
        e.receive(p, query(2), tick);
        Message.Result refused = assertInstanceOf(Message.Result.class, p.last());
        assertEquals(Status.UNSUPPORTED, refused.answers().getFirst().status(), "never served from an old grant");
        assertTrue(e.hasSession(p.id), "the session stays open");
        Player late = new Player();
        negotiate(e, late);
        assertEquals(EXTENSIONS, ((Message.Welcome) late.last()).grants());

        e.reconfigure(new CompanionConfig(true, true, false, 4, 8, 64, 5_000, false, false, false, false, false));
        clock.advanceMillis(1_000);
        e.receive(p, query(3), tick);
        assertEquals(Status.OK, ((Message.Result) p.last()).answers().getFirst().status());
    }

    @Test
    void lowerPlayerLimitsApplyToOpenSessions() {
        CompanionEndpoint<Player> e = endpoint(new CompanionConfig(true, true, false, 20, 64, 64, 5_000, false));
        Player p = new Player();
        negotiate(e, p);
        for (int i = 1; i <= 5; i++) {
            e.receive(p, query(i), tick);
            assertInstanceOf(Message.Result.class, p.last());
        }
        e.reconfigure(new CompanionConfig(true, true, false, 1, 1, 64, 5_000, false));
        e.receive(p, query(6), tick);
        assertInstanceOf(Message.Result.class, p.last());
        e.receive(p, query(7), tick);
        assertInstanceOf(Message.Busy.class, p.last(), "the new burst of 1 is enforced at once");
        assertEquals(1, e.offer().limits().requestsPerSecond(), "new WELCOMEs advertise the new limits");
    }

    @Test
    void byeAllEndsEverySessionAndForgetsIt() {
        CompanionEndpoint<Player> e = endpoint();
        Player a = new Player(), b = new Player(), gone = new Player();
        negotiate(e, a);
        negotiate(e, b);
        negotiate(e, gone);
        java.util.Map<UUID, Player> online = java.util.Map.of(a.id, a, b.id, b);
        e.byeAll(online::get);
        assertInstanceOf(Message.Bye.class, a.last());
        assertInstanceOf(Message.Bye.class, b.last());
        assertInstanceOf(Message.Welcome.class, gone.last(), "a player no longer online is not sent anything");
        assertEquals(0, e.sessionCount());
        assertEquals(0, e.helloEntries());
        int before = a.received.size();
        e.receive(a, query(9), tick);
        assertEquals(before, a.received.size(), "no reply without a session");
    }
}
