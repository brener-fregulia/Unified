package unified.protocol.negotiation;

import unified.protocol.message.Message;
import unified.protocol.message.Message.Hello;
import unified.protocol.message.Message.VersionMismatch;
import unified.protocol.message.Message.Welcome;

/** The server's answer to a HELLO. Pure: the adapter supplies a random, non-zero session id. */
public final class Negotiation {
    private Negotiation() {
    }

    /** The highest version both ranges contain, or 0 when they do not overlap. */
    public static int chooseProtocol(int clientMin, int clientMax, int serverMin, int serverMax) {
        int high = Math.min(clientMax, serverMax);
        return high >= Math.max(clientMin, serverMin) ? high : 0;
    }

    /** A WELCOME advertising every enabled capability, or a VERSION_MISMATCH carrying the server's range. */
    public static Message answer(Hello hello, ServerOffer offer, long sessionId) {
        int protocol = chooseProtocol(hello.minProtocol(), hello.maxProtocol(), offer.minProtocol(),
                offer.maxProtocol());
        if (protocol == 0) {
            return new VersionMismatch(offer.minProtocol(), offer.maxProtocol());
        }
        return new Welcome(protocol, sessionId, offer.enabled(), offer.limits());
    }
}
