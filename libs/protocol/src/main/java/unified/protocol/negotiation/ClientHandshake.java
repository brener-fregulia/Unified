package unified.protocol.negotiation;

import java.util.Map;
import java.util.Optional;
import unified.protocol.MonotonicClock;
import unified.protocol.NamespacedId;
import unified.protocol.ProtocolLimits;
import unified.protocol.message.Message;
import unified.protocol.message.Message.Hello;
import unified.protocol.message.Message.VersionMismatch;
import unified.protocol.message.Message.Welcome;

/**
 * The client side of negotiation for one connection. Strictly optional: when the server has not registered the
 * channel the client sends nothing and stays client-only; a missing WELCOME after
 * {@link ProtocolLimits#HANDSHAKE_TIMEOUT_MILLIS}, a VERSION_MISMATCH or an unusable WELCOME all end in
 * {@link State#ABSENT} for the rest of the connection. Single-threaded (the client thread).
 */
public final class ClientHandshake {
    public enum State {
        /** Not started for this connection. */
        IDLE,
        /** HELLO sent, waiting for the server. */
        AWAITING,
        /** A session exists. */
        READY,
        /** No usable companion on this connection; client-only behavior. */
        ABSENT
    }

    private final int minProtocol;
    private final int maxProtocol;
    private final Map<NamespacedId, Integer> understood;
    private final MonotonicClock clock;
    private State state = State.IDLE;
    private long sentAt;
    private ClientSession session;

    public ClientHandshake(int minProtocol, int maxProtocol, Map<NamespacedId, Integer> understood,
            MonotonicClock clock) {
        new Hello(minProtocol, maxProtocol);
        this.minProtocol = minProtocol;
        this.maxProtocol = maxProtocol;
        this.understood = Map.copyOf(understood);
        this.clock = clock;
    }

    /**
     * Called once after joining. Returns the HELLO to send, or nothing when the server cannot receive the channel.
     */
    public Optional<Hello> start(boolean serverListensOnChannel) {
        if (state != State.IDLE) {
            return Optional.empty();
        }
        if (!serverListensOnChannel) {
            state = State.ABSENT;
            return Optional.empty();
        }
        state = State.AWAITING;
        sentAt = clock.nanos();
        return Optional.of(new Hello(minProtocol, maxProtocol));
    }

    /** Handles a negotiation frame; anything else is ignored here. */
    public void receive(Message message) {
        if (state() == State.READY && message instanceof Welcome again && session != null
                && again.sessionId() == session.sessionId() && again.protocol() == session.protocol()) {
            // SC9.2: the answer to SCHEMAS regrants the same session; anything else in READY is ignored.
            session = ClientSession.from(again, understood);
            return;
        }
        if (state() != State.AWAITING) {
            return;
        }
        if (message instanceof Welcome welcome) {
            if (welcome.protocol() < minProtocol || welcome.protocol() > maxProtocol) {
                state = State.ABSENT;
                return;
            }
            session = ClientSession.from(welcome, understood);
            state = State.READY;
        } else if (message instanceof VersionMismatch) {
            state = State.ABSENT;
        }
    }

    /** The current state, applying the handshake timeout. */
    public State state() {
        if (state == State.AWAITING
                && clock.nanos() - sentAt >= ProtocolLimits.HANDSHAKE_TIMEOUT_MILLIS * 1_000_000L) {
            state = State.ABSENT;
        }
        return state;
    }

    public Optional<ClientSession> session() {
        return state() == State.READY ? Optional.of(session) : Optional.empty();
    }

    /** Ends the session (BYE, NOT_NEGOTIATED, or the feature turned off); stays client-only until the next join. */
    public void close() {
        session = null;
        state = State.ABSENT;
    }

    /** Disconnect: forget everything; the next connection starts again from {@link State#IDLE}. */
    public void reset() {
        session = null;
        state = State.IDLE;
    }
}
