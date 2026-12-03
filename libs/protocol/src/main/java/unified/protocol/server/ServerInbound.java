package unified.protocol.server;

import unified.protocol.ProtocolException;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.FailureCode;
import unified.protocol.message.Message;
import unified.protocol.message.Message.Bye;
import unified.protocol.message.Message.Failure;
import unified.protocol.message.Message.Hello;
import unified.protocol.message.Message.Query;

/**
 * Steps 1–2 for every serverbound frame: decode within limits and route by session state. A player without a session
 * gets no reply and no state for anything but a valid HELLO, so non-participating players cost nothing beyond the
 * frame they chose to send.
 */
public final class ServerInbound {
    private ServerInbound() {
    }

    /** What the adapter should do with a frame. */
    public sealed interface Inbound {
        /** Drop silently: no reply, no state. */
        record Ignored(ValidationStep step) implements Inbound {
        }

        /** Reply with {@code reply}; close the session when {@code closeSession}. */
        record Malformed(Failure reply, boolean closeSession) implements Inbound {
        }

        /** Negotiate (or renegotiate) with {@code unified.protocol.negotiation.Negotiation}. */
        record HelloReceived(Hello hello) implements Inbound {
        }

        /** Drop the session. */
        record ByeReceived() implements Inbound {
        }

        /** Answer with {@link QueryPipeline}. */
        record QueryReceived(Query query) implements Inbound {
        }
    }

    public static Inbound classify(ServerSession session, byte[] frame) {
        Message message;
        try {
            message = Codec.decode(frame, Direction.SERVERBOUND);
        } catch (ProtocolException e) {
            if (session == null) {
                return new Inbound.Ignored(ValidationStep.FORMAT);
            }
            boolean close = session.recordMalformed();
            return new Inbound.Malformed(new Failure(0, close ? FailureCode.NOT_NEGOTIATED : FailureCode.MALFORMED),
                    close);
        }
        return switch (message) {
            case Hello hello -> new Inbound.HelloReceived(hello);
            case Bye bye -> session == null ? new Inbound.Ignored(ValidationStep.SESSION) : new Inbound.ByeReceived();
            case Query query -> session == null
                    ? new Inbound.Ignored(ValidationStep.SESSION)
                    : new Inbound.QueryReceived(query);
            default -> throw new IllegalStateException("clientbound frame decoded as serverbound: " + message.type());
        };
    }
}
