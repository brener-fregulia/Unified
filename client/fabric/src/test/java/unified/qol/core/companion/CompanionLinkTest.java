package unified.qol.core.companion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.slf4j.helpers.NOPLogger;
import unified.protocol.MonotonicClock;
import unified.protocol.NamespacedId;
import unified.protocol.Revision;
import unified.protocol.Target;
import unified.protocol.capability.ShulkerBoxSummary;
import unified.protocol.capability.TrialSpawnerCooldown;
import unified.protocol.message.Answer;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.FailureCode;
import unified.protocol.message.Message;
import unified.protocol.message.ServerLimits;
import unified.protocol.message.Status;
import unified.protocol.negotiation.ClientHandshake;
import unified.protocol.request.RequestTracker;
import unified.protocol.request.TargetKey;

/**
 * The client's companion link without Minecraft (SC8.1, BUG-SC8-01): when HELLO may leave, that a request is recorded
 * only when the transport took it, and the query discipline (negotiated capabilities only, rate limit, BUSY backoff,
 * stale and late answers). Control frames (HELLO) and data frames (QUERY) are counted separately.
 */
class CompanionLinkTest {
    private static final long SESSION = 77;
    private static final NamespacedId OVERWORLD = NamespacedId.of("minecraft", "overworld");
    private static final Map<NamespacedId, Integer> UNDERSTOOD = Map.of(TrialSpawnerCooldown.ID,
            TrialSpawnerCooldown.SCHEMA, ShulkerBoxSummary.ID, ShulkerBoxSummary.SCHEMA);

    private long nanos;
    private final MonotonicClock clock = () -> nanos;
    private boolean wanted = true;

    /** A channel whose availability and failures the test controls; records decoded frames. */
    private static final class FakeTransport implements CompanionLink.Transport {
        boolean canSend = true;
        boolean fail;
        final List<Message> sent = new ArrayList<>();

        @Override
        public boolean canSend() {
            return canSend;
        }

        @Override
        public void send(byte[] frame) {
            if (fail) {
                throw new IllegalStateException("connection closed (injected)");
            }
            sent.add(Codec.decode(frame, Direction.SERVERBOUND));
        }

        long count(Class<? extends Message> type) {
            return sent.stream().filter(type::isInstance).count();
        }
    }

    /** Records what consumers hear. */
    private static final class Recorder implements CompanionClient.Listener {
        final List<String> events = new ArrayList<>();

        @Override
        public void onAnswer(TargetKey key, RequestTracker.Match.Kind kind, Answer answer) {
            events.add("answer " + kind + " " + key.generation() + " " + answer.status());
        }

        @Override
        public void onNoAnswer(TargetKey key, long retryAfterMillis) {
            events.add("none " + key.generation() + " " + retryAfterMillis);
        }

        @Override
        public void onSessionEnd() {
            events.add("end");
        }
    }

    private final FakeTransport transport = new FakeTransport();
    private final Recorder cooldowns = new Recorder();
    private final Recorder shulkers = new Recorder();
    private final Map<NamespacedId, CompanionClient.Listener> listeners = new HashMap<>(Map.of(
            TrialSpawnerCooldown.ID, cooldowns, ShulkerBoxSummary.ID, shulkers));

    private CompanionLink link() {
        return new CompanionLink(transport, clock, UNDERSTOOD, listeners, () -> wanted, NOPLogger.NOP_LOGGER);
    }

    private static void welcome(CompanionLink link, List<unified.protocol.message.Grant> grants, int rps, int burst) {
        link.receive(Codec.encode(new Message.Welcome(1, SESSION, grants, new ServerLimits(rps, burst, 4)),
                Direction.CLIENTBOUND));
    }

    private static CompanionLink ready(CompanionLink link) {
        link.tick();
        welcome(link, List.of(TrialSpawnerCooldown.GRANT, ShulkerBoxSummary.GRANT), 4, 8);
        return link;
    }

    private static TargetKey key(long generation) {
        return new TargetKey(SESSION, OVERWORLD,
                new Target.Block(1, 2, (int) generation, NamespacedId.of("minecraft", "shulker_box")), generation);
    }

    private static byte[] result(int requestId, int grantIndex, Status status) {
        return Codec.encode(new Message.Result(requestId, List.of(new Answer(grantIndex, status,
                status == Status.OK ? Revision.of(1) : Revision.NONE, status == Status.OK ? new byte[] {1} : null))),
                Direction.CLIENTBOUND);
    }

    // ---- BUG-SC8-01: when HELLO may leave ----

    @Test
    void creatingTheLinkSendsNothingTheFirstTickSendsHello() {
        CompanionLink link = link();
        assertTrue(transport.sent.isEmpty(), "nothing during connection set-up (JOIN): the client's own channel "
                + "registration is sent after the JOIN callbacks");
        link.tick();
        assertEquals(1, transport.count(Message.Hello.class));
        assertEquals(ClientHandshake.State.AWAITING, link.state());
        link.tick();
        assertEquals(1, transport.count(Message.Hello.class), "one HELLO per connection");
        assertEquals(1, link.hellosSent());
        assertEquals(0, link.queriesSent());
    }

    @Test
    void helloWaitsForTheServersChannelAndForTargetInfo() {
        CompanionLink link = link();
        transport.canSend = false;
        wanted = true;
        for (int i = 0; i < 5; i++) {
            link.tick();
        }
        assertTrue(transport.sent.isEmpty(), "never to a server without the channel");
        assertEquals(ClientHandshake.State.IDLE, link.state(), "a later announcement still starts it");
        transport.canSend = true;
        wanted = false;
        link.tick();
        assertTrue(transport.sent.isEmpty(), "not while Target Info is disabled");
        wanted = true;
        link.tick();
        assertEquals(1, transport.count(Message.Hello.class));
    }

    @Test
    void aHelloTheTransportRejectedIsRetriedNotAwaited() {
        CompanionLink link = link();
        transport.fail = true;
        link.tick();
        assertEquals(ClientHandshake.State.IDLE, link.state(), "not sent, so not awaiting a WELCOME");
        assertEquals(0, link.hellosSent());
        transport.fail = false;
        link.tick();
        assertEquals(1, transport.count(Message.Hello.class));
    }

    @Test
    void aLostWelcomeEndsClientOnlyWithoutQueries() {
        CompanionLink link = link();
        link.tick();
        nanos += 5_000_000_000L; // handshake timeout
        link.tick();
        assertEquals(ClientHandshake.State.ABSENT, link.state());
        assertFalse(link.query(key(1), ShulkerBoxSummary.ID, Revision.NONE));
        assertEquals(0, transport.count(Message.Query.class));
    }

    // ---- Transport failures never create pending requests ----

    @Test
    void aQueryTheChannelCannotSendIsNotRecorded() {
        CompanionLink link = ready(link());
        transport.canSend = false;
        assertFalse(link.query(key(1), ShulkerBoxSummary.ID, Revision.NONE));
        assertEquals(0, link.pendingCount(), "no phantom pending request");
        assertEquals(0, transport.count(Message.Query.class));
        transport.canSend = true;
        transport.fail = true;
        assertFalse(link.query(key(1), ShulkerBoxSummary.ID, Revision.NONE));
        assertEquals(0, link.pendingCount(), "a send that threw is not pending either");
        assertEquals(0, link.queriesSent());
        transport.fail = false;
        // An unsendable channel spends no token; a send that threw spent one (the connection is closing anyway).
        for (int i = 0; i < 7; i++) {
            assertTrue(link.query(key(i + 10), ShulkerBoxSummary.ID, Revision.NONE), "query " + i);
        }
        assertFalse(link.query(key(99), ShulkerBoxSummary.ID, Revision.NONE), "burst of 8 less the thrown send");
        nanos += 1_000_000_000L;
        link.tick(); // timeouts: every pending request is reported once
        assertEquals(0, link.pendingCount());
        assertEquals(7, shulkers.events.stream().filter(e -> e.startsWith("none")).count());
    }

    // ---- Only negotiated capabilities, only with a session ----

    @Test
    void noSessionOrNoGrantMeansNoQuery() {
        CompanionLink link = link();
        assertFalse(link.query(key(1), ShulkerBoxSummary.ID, Revision.NONE), "before the handshake");
        link.tick();
        assertFalse(link.query(key(1), ShulkerBoxSummary.ID, Revision.NONE), "while awaiting WELCOME");
        welcome(link, List.of(TrialSpawnerCooldown.GRANT), 4, 8);
        assertFalse(link.query(key(1), ShulkerBoxSummary.ID, Revision.NONE), "capability not granted");
        assertTrue(link.query(key(1), TrialSpawnerCooldown.ID, Revision.NONE), "the granted one");
        TargetKey otherSession = new TargetKey(SESSION + 1, OVERWORLD, key(2).target(), 2);
        assertFalse(link.query(otherSession, TrialSpawnerCooldown.ID, Revision.NONE), "an earlier session's key");
        assertEquals(1, transport.count(Message.Query.class));
        Message.Query query = (Message.Query) transport.sent.getLast();
        assertEquals(1, query.items().size(), "one capability per query");
        assertEquals(0, query.items().getFirst().grantIndex());
    }

    @Test
    void theRevisionIsSentForRevalidation() {
        CompanionLink link = ready(link());
        assertTrue(link.query(key(1), ShulkerBoxSummary.ID, Revision.of(42)));
        Message.Query query = (Message.Query) transport.sent.getLast();
        assertEquals(Revision.of(42), query.items().getFirst().known(), "NOT_MODIFIED stays possible");
        assertEquals(1, query.items().getFirst().grantIndex());
    }

    // ---- Answers reach the right target only ----

    @Test
    void lateAnswersAreStaleAndUnknownIdsIgnored() {
        CompanionLink link = ready(link());
        link.observe(key(1));
        assertTrue(link.query(key(1), ShulkerBoxSummary.ID, Revision.NONE));
        int first = ((Message.Query) transport.sent.getLast()).requestId();
        link.observe(key(2)); // the player looked elsewhere
        link.receive(result(first, 1, Status.OK));
        assertEquals(List.of("answer STALE 1 OK"), shulkers.events, "never shown for the current target");
        link.receive(result(first, 1, Status.OK));
        link.receive(result(999, 1, Status.OK));
        assertEquals(1, shulkers.events.size(), "duplicate and unknown ids are ignored");
        assertTrue(cooldowns.events.isEmpty(), "dispatched by the grant's capability");
    }

    @Test
    void busyHoldsEveryQueryUntilTheHintPasses() {
        CompanionLink link = ready(link());
        assertTrue(link.query(key(1), ShulkerBoxSummary.ID, Revision.NONE));
        int id = ((Message.Query) transport.sent.getLast()).requestId();
        link.receive(Codec.encode(new Message.Busy(id, 300), Direction.CLIENTBOUND));
        assertEquals(List.of("none 1 300"), shulkers.events);
        assertFalse(link.query(key(2), TrialSpawnerCooldown.ID, Revision.NONE), "any target, any capability");
        nanos += 299_000_000L;
        assertFalse(link.query(key(2), TrialSpawnerCooldown.ID, Revision.NONE));
        nanos += 1_000_000L;
        assertTrue(link.query(key(2), TrialSpawnerCooldown.ID, Revision.NONE));
        assertEquals(2, link.queriesSent());
    }

    @Test
    void theClientKeepsTheNegotiatedRate() {
        CompanionLink link = link();
        link.tick();
        welcome(link, List.of(ShulkerBoxSummary.GRANT), 2, 2);
        assertTrue(link.query(key(1), ShulkerBoxSummary.ID, Revision.NONE));
        assertTrue(link.query(key(2), ShulkerBoxSummary.ID, Revision.NONE));
        assertFalse(link.query(key(3), ShulkerBoxSummary.ID, Revision.NONE), "burst 2");
        nanos += 500_000_000L;
        assertTrue(link.query(key(3), ShulkerBoxSummary.ID, Revision.NONE), "2 per second");
        assertEquals(3, transport.count(Message.Query.class));
    }

    @Test
    void byeAndNotNegotiatedEndTheSession() {
        CompanionLink link = ready(link());
        assertTrue(link.query(key(1), ShulkerBoxSummary.ID, Revision.NONE));
        link.receive(Codec.encode(new Message.Bye(), Direction.CLIENTBOUND));
        assertTrue(shulkers.events.contains("end") && cooldowns.events.contains("end"));
        assertEquals(0, link.pendingCount());
        assertFalse(link.query(key(2), ShulkerBoxSummary.ID, Revision.NONE));
        link.tick();
        assertEquals(1, transport.count(Message.Hello.class), "no new HELLO on this connection");

        CompanionLink other = ready(link());
        other.receive(Codec.encode(new Message.Failure(0, FailureCode.NOT_NEGOTIATED), Direction.CLIENTBOUND));
        assertTrue(other.session().isEmpty());
        assertInstanceOf(Message.Hello.class, transport.sent.getLast());
    }

    // SC9.2 extensions (administration specification §5).

    private static final List<unified.protocol.message.Grant> WITH_EXTENSIONS = List.of(TrialSpawnerCooldown.GRANT,
            unified.protocol.negotiation.Extensions.OFFER_CHANGED, unified.protocol.negotiation.Extensions.SCHEMAS,
            unified.protocol.negotiation.Extensions.ADMIN);

    @Test
    void anOldServerGetsNoExtensionFrame() {
        CompanionLink link = ready(link());
        assertEquals(1, transport.sent.size(), "HELLO only");
        assertEquals(0, link.admin(new unified.protocol.admin.AdminOp.Info()), "admin not granted: nothing sent");
    }

    @Test
    void declaresTheExtensionsOnceAndKeepsTheSessionOnTheRegrant() {
        CompanionLink link = link();
        link.tick();
        welcome(link, WITH_EXTENSIONS, 4, 8);
        Message.Schemas schemas = (Message.Schemas) transport.sent.getLast();
        assertEquals(List.of(new Message.SchemaSet(1, List.of(1)), new Message.SchemaSet(3, List.of(1))),
                schemas.sets());
        welcome(link, WITH_EXTENSIONS, 4, 8);
        assertEquals(1, transport.count(Message.Schemas.class), "the regrant is not answered again");
        assertTrue(link.session().isPresent());
        int id = link.admin(new unified.protocol.admin.AdminOp.Info());
        assertEquals(1, id);
        link.receive(Codec.encode(Message.AdminResult.of(1, 1, unified.protocol.admin.AdminStatus.DENIED, 0),
                Direction.CLIENTBOUND));
        assertEquals(1, link.adminResults().size());
    }

    @Test
    void offerChangedRenegotiatesWithANewHello() {
        CompanionLink link = link();
        link.tick();
        welcome(link, WITH_EXTENSIONS, 4, 8);
        link.receive(Codec.encode(new Message.OfferChanged(), Direction.CLIENTBOUND));
        assertTrue(link.session().isEmpty());
        assertEquals(List.of("end"), cooldowns.events);
        link.tick();
        assertEquals(2, transport.count(Message.Hello.class), "a new HELLO on the next tick");
        assertEquals(1, link.offerChanges());
    }
}
