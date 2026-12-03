package unified.protocol.server;

import java.util.List;
import unified.protocol.MonotonicClock;
import unified.protocol.ProtocolLimits;
import unified.protocol.message.Grant;
import unified.protocol.message.Message.Welcome;

/**
 * Per-player server state, created only from a WELCOME the server sent, so a player who never negotiated has none.
 * Holds the negotiated grants, the player's token bucket and a malformed-frame counter. Server thread only; the
 * adapter drops it on disconnect, BYE, server stop or plugin disable.
 */
public final class ServerSession {
    private final long id;
    private final int protocol;
    private final List<Grant> grants;
    private final TokenBucket bucket;
    private int malformed;
    private boolean closed;

    private ServerSession(Welcome welcome, MonotonicClock clock) {
        this.id = welcome.sessionId();
        this.protocol = welcome.protocol();
        this.grants = welcome.grants();
        this.bucket = new TokenBucket(welcome.limits().requestsPerSecond(), welcome.limits().burst(), clock);
    }

    public static ServerSession open(Welcome welcome, MonotonicClock clock) {
        return new ServerSession(welcome, clock);
    }

    public long id() {
        return id;
    }

    public int protocol() {
        return protocol;
    }

    /** The grant for a query's index, or {@code null} when the index was not negotiated. */
    public Grant grant(int index) {
        return index >= 0 && index < grants.size() ? grants.get(index) : null;
    }

    TokenBucket bucket() {
        return bucket;
    }

    /** Counts a malformed frame; returns true once the session should be closed. */
    public boolean recordMalformed() {
        if (++malformed >= ProtocolLimits.MAX_MALFORMED_FRAMES) {
            closed = true;
        }
        return closed;
    }

    public boolean closed() {
        return closed;
    }
}
