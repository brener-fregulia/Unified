package unified.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.List;
import org.junit.jupiter.api.Test;
import unified.protocol.message.CapabilityQuery;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.FailureCode;
import unified.protocol.message.Message;
import unified.protocol.message.ServerLimits;
import unified.protocol.server.ServerInbound;
import unified.protocol.server.ServerInbound.Inbound;
import unified.protocol.server.ServerSession;
import unified.protocol.server.ValidationStep;

class InboundTest {
    final FakeClock clock = new FakeClock();
    final byte[] query = Codec.encode(new Message.Query(1, NamespacedId.parse("minecraft:overworld"),
            new Target.Block(0, 0, 0, NamespacedId.parse("minecraft:chest")),
            List.of(new CapabilityQuery(0, Revision.NONE))), Direction.SERVERBOUND);

    ServerSession session() {
        return ServerSession.open(new Message.Welcome(1, 5, List.of(VectorsTest.COOLDOWN), ServerLimits.defaults()),
                clock);
    }

    @Test
    void unnegotiatedPlayersGetNoReplyForQueriesOrGarbage() {
        assertEquals(new Inbound.Ignored(ValidationStep.SESSION), ServerInbound.classify(null, query));
        assertEquals(new Inbound.Ignored(ValidationStep.FORMAT), ServerInbound.classify(null, new byte[] {0x55}));
        assertEquals(new Inbound.Ignored(ValidationStep.SESSION),
                ServerInbound.classify(null, Codec.encode(new Message.Bye(), Direction.SERVERBOUND)));
    }

    @Test
    void helloIsAcceptedWithOrWithoutASession() {
        byte[] hello = Codec.encode(new Message.Hello(1, 1), Direction.SERVERBOUND);
        assertEquals(new Inbound.HelloReceived(new Message.Hello(1, 1)), ServerInbound.classify(null, hello));
        assertInstanceOf(Inbound.HelloReceived.class, ServerInbound.classify(session(), hello));
    }

    @Test
    void negotiatedQueriesAreRouted() {
        assertInstanceOf(Inbound.QueryReceived.class, ServerInbound.classify(session(), query));
        assertInstanceOf(Inbound.ByeReceived.class,
                ServerInbound.classify(session(), Codec.encode(new Message.Bye(), Direction.SERVERBOUND)));
    }

    @Test
    void malformedFramesAreCountedAndEventuallyCloseTheSession() {
        ServerSession session = session();
        byte[] garbage = {0x10, 0x00};
        for (int i = 1; i < ProtocolLimits.MAX_MALFORMED_FRAMES; i++) {
            assertEquals(new Inbound.Malformed(new Message.Failure(0, FailureCode.MALFORMED), false),
                    ServerInbound.classify(session, garbage));
        }
        assertEquals(new Inbound.Malformed(new Message.Failure(0, FailureCode.NOT_NEGOTIATED), true),
                ServerInbound.classify(session, garbage));
    }

    @Test
    void clientboundFramesSentByAClientAreMalformed() {
        byte[] welcome = Codec.encode(new Message.Busy(1, 0), Direction.CLIENTBOUND);
        assertInstanceOf(Inbound.Malformed.class, ServerInbound.classify(session(), welcome));
    }
}
