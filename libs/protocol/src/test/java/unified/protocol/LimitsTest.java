package unified.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import unified.protocol.message.Answer;
import unified.protocol.message.CapabilityQuery;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.Grant;
import unified.protocol.message.Message;
import unified.protocol.message.ServerLimits;

/** The fixed limits make every valid frame fit by construction, far below Minecraft's own caps. */
class LimitsTest {
    static NamespacedId longestId(char fill) {
        return NamespacedId.of("u", String.valueOf(fill).repeat(ProtocolLimits.MAX_ID_BYTES - 2));
    }

    @Test
    void protocolLimitsStayBelowMinecraftTransportLimits() {
        assertTrue(ProtocolLimits.MAX_SERVERBOUND_FRAME < ProtocolLimits.MINECRAFT_MAX_SERVERBOUND_PAYLOAD);
        assertTrue(ProtocolLimits.MAX_CLIENTBOUND_FRAME < ProtocolLimits.MINECRAFT_MAX_CLIENTBOUND_PAYLOAD);
        assertEquals("unified:companion", NamespacedId.parse(ProtocolLimits.CHANNEL).toString());
    }

    @Test
    void worstCaseQueryFitsTheServerboundLimit() {
        List<CapabilityQuery> items = new ArrayList<>();
        for (int i = 0; i < ProtocolLimits.MAX_QUERY_ITEMS; i++) {
            items.add(new CapabilityQuery(ProtocolLimits.MAX_CAPABILITIES - 1 - i, Revision.of(Long.MIN_VALUE)));
        }
        Target entity = new Target.Entity(Integer.MAX_VALUE, new UUID(-1, -1), longestId('e'));
        Target block = new Target.Block(-ProtocolLimits.MAX_HORIZONTAL_COORDINATE, ProtocolLimits.MIN_Y,
                ProtocolLimits.MAX_HORIZONTAL_COORDINATE, longestId('b'));
        for (Target target : List.of(entity, block)) {
            byte[] frame = Codec.encode(new Message.Query(Integer.MAX_VALUE, longestId('d'), target, items),
                    Direction.SERVERBOUND);
            assertTrue(frame.length <= ProtocolLimits.MAX_SERVERBOUND_FRAME, frame.length + " bytes");
        }
    }

    @Test
    void worstCaseResultAndWelcomeFitTheClientboundLimit() {
        List<Answer> answers = new ArrayList<>();
        for (int i = 0; i < ProtocolLimits.MAX_QUERY_ITEMS; i++) {
            answers.add(Answer.ok(ProtocolLimits.MAX_CAPABILITIES - 1 - i, Revision.of(-1),
                    new byte[ProtocolLimits.MAX_ANSWER_DATA]));
        }
        byte[] result = Codec.encode(new Message.Result(Integer.MAX_VALUE, answers), Direction.CLIENTBOUND);
        assertTrue(result.length <= ProtocolLimits.MAX_CLIENTBOUND_FRAME, result.length + " bytes");

        List<Grant> grants = new ArrayList<>();
        for (int i = 0; i < ProtocolLimits.MAX_CAPABILITIES; i++) {
            grants.add(new Grant(NamespacedId.of("u", String.format("%062d", i)), Integer.MAX_VALUE,
                    TargetKind.ENTITY));
        }
        byte[] welcome = Codec.encode(new Message.Welcome(Integer.MAX_VALUE, -1, grants, ServerLimits.defaults()),
                Direction.CLIENTBOUND);
        assertTrue(welcome.length <= ProtocolLimits.MAX_CLIENTBOUND_FRAME, welcome.length + " bytes");
    }

    @Test
    void framesAreEncodedOnlyInTheirOwnDirection() {
        assertEquals(ProtocolException.Reason.WRONG_DIRECTION, assertThrows(ProtocolException.class,
                () -> Codec.encode(new Message.Hello(1, 1), Direction.CLIENTBOUND)).reason());
        assertEquals(ProtocolException.Reason.WRONG_DIRECTION, assertThrows(ProtocolException.class,
                () -> Codec.encode(new Message.Busy(1, 0), Direction.SERVERBOUND)).reason());
    }

    @Test
    void answersCarryDataOnlyWhenOk() {
        assertThrows(ProtocolException.class,
                () -> new Answer(0, unified.protocol.message.Status.NOT_MODIFIED, Revision.of(1), new byte[0]));
        assertThrows(ProtocolException.class,
                () -> new Answer(0, unified.protocol.message.Status.DENIED, Revision.NONE, new byte[1]));
        assertThrows(ProtocolException.class,
                () -> Answer.ok(0, Revision.NONE, new byte[ProtocolLimits.MAX_ANSWER_DATA + 1]));
    }
}
