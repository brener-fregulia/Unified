package unified.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import unified.protocol.message.Grant;
import unified.protocol.message.Message;
import unified.protocol.message.ServerLimits;
import unified.protocol.negotiation.ClientHandshake;
import unified.protocol.negotiation.ClientHandshake.State;
import unified.protocol.negotiation.ClientSession;
import unified.protocol.negotiation.Negotiation;
import unified.protocol.negotiation.ServerOffer;

class NegotiationTest {
    static final Grant COOLDOWN = VectorsTest.COOLDOWN;
    static final Grant OWNER = VectorsTest.OWNER;
    static final Grant FUTURE = new Grant(NamespacedId.of("unified", "future_thing"), 1, TargetKind.BLOCK);

    final FakeClock clock = new FakeClock();

    ClientHandshake client(Map<NamespacedId, Integer> understood) {
        return new ClientHandshake(1, 1, understood, clock);
    }

    @Test
    void protocolChoiceIsTheHighestCommonVersion() {
        assertEquals(1, Negotiation.chooseProtocol(1, 1, 1, 1));
        assertEquals(3, Negotiation.chooseProtocol(1, 5, 2, 3));
        assertEquals(2, Negotiation.chooseProtocol(2, 2, 1, 4));
        assertEquals(0, Negotiation.chooseProtocol(1, 1, 2, 3));
        assertEquals(0, Negotiation.chooseProtocol(4, 5, 1, 3));
    }

    @Test
    void serverAdvertisesOnlyWhatItsPolicyEnables() {
        ServerOffer offer = new ServerOffer(1, 1, List.of(OWNER), ServerLimits.defaults());
        Message.Welcome welcome = assertInstanceOf(Message.Welcome.class,
                Negotiation.answer(new Message.Hello(1, 1), offer, 77));
        assertEquals(List.of(OWNER), welcome.grants());
        assertEquals(77, welcome.sessionId());
    }

    @Test
    void unsupportedVersionFailsGracefullyOnBothSides() {
        ServerOffer offer = new ServerOffer(2, 3, List.of(OWNER), ServerLimits.defaults());
        Message answer = Negotiation.answer(new Message.Hello(1, 1), offer, 77);
        assertEquals(new Message.VersionMismatch(2, 3), answer);

        ClientHandshake handshake = client(Map.of(OWNER.id(), 1));
        handshake.start(true);
        handshake.receive(answer);
        assertEquals(State.ABSENT, handshake.state());
        assertTrue(handshake.session().isEmpty());
    }

    @Test
    void clientWithoutCompanionChannelSendsNothing() {
        ClientHandshake handshake = client(Map.of(OWNER.id(), 1));
        assertTrue(handshake.start(false).isEmpty());
        assertEquals(State.ABSENT, handshake.state());
        assertTrue(handshake.start(true).isEmpty(), "never retried on the same connection");
    }

    @Test
    void missingWelcomeTimesOutToClientOnly() {
        ClientHandshake handshake = client(Map.of(OWNER.id(), 1));
        assertEquals(new Message.Hello(1, 1), handshake.start(true).orElseThrow());
        clock.advanceMillis(ProtocolLimits.HANDSHAKE_TIMEOUT_MILLIS - 1);
        assertEquals(State.AWAITING, handshake.state());
        clock.advanceMillis(1);
        assertEquals(State.ABSENT, handshake.state());
        handshake.receive(new Message.Welcome(1, 5, List.of(OWNER), ServerLimits.defaults()));
        assertEquals(State.ABSENT, handshake.state(), "a late WELCOME is ignored");
    }

    @Test
    void unknownCapabilitiesAndOtherSchemasAreIgnored() {
        ClientHandshake handshake = client(Map.of(OWNER.id(), 1, COOLDOWN.id(), 2));
        handshake.start(true);
        handshake.receive(new Message.Welcome(1, 9, List.of(FUTURE, COOLDOWN, OWNER), ServerLimits.defaults()));
        ClientSession session = handshake.session().orElseThrow();
        assertFalse(session.supports(FUTURE.id()), "unknown to this client");
        assertFalse(session.supports(COOLDOWN.id()), "server schema 1, client reads 2");
        assertEquals(2, session.grantIndex(OWNER.id()).orElseThrow(), "index in the server's list");
        assertEquals(OWNER.id(), session.capability(2));
    }

    @Test
    void clientMayDeclineASupportedCapability() {
        ClientHandshake handshake = client(Map.of(OWNER.id(), 1));
        handshake.start(true);
        handshake.receive(new Message.Welcome(1, 9, List.of(COOLDOWN, OWNER), ServerLimits.defaults()));
        assertFalse(handshake.session().orElseThrow().supports(COOLDOWN.id()));
    }

    @Test
    void welcomeOutsideTheClientRangeIsRejected() {
        ClientHandshake handshake = client(Map.of(OWNER.id(), 1));
        handshake.start(true);
        handshake.receive(new Message.Welcome(2, 9, List.of(OWNER), ServerLimits.defaults()));
        assertEquals(State.ABSENT, handshake.state());
    }

    @Test
    void resetStartsOverOnTheNextConnection() {
        ClientHandshake handshake = client(Map.of(OWNER.id(), 1));
        handshake.start(true);
        handshake.receive(new Message.Welcome(1, 9, List.of(OWNER), ServerLimits.defaults()));
        assertEquals(State.READY, handshake.state());
        handshake.close();
        assertTrue(handshake.session().isEmpty());
        handshake.reset();
        assertEquals(State.IDLE, handshake.state());
        assertTrue(handshake.start(true).isPresent());
    }
}
