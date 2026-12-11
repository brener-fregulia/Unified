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
    private TokenBucket bucket;
    private int malformed;
    private boolean closed;
    private long quietUntil;
    private boolean quiet;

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

    /** The capabilities granted in the WELCOME, in index order (diagnostics; never the session id). */
    public List<Grant> grants() {
        return grants;
    }

    /** The grant for a query's index, or {@code null} when the index was not negotiated. */
    public Grant grant(int index) {
        return index >= 0 && index < grants.size() ? grants.get(index) : null;
    }

    TokenBucket bucket() {
        return bucket;
    }

    /**
     * New per-player limits applied live (SC9.1): a fresh bucket with the new rate and burst. The client still paces
     * itself by the limits its WELCOME advertised; the server enforces these, answering BUSY beyond them.
     */
    void limits(int requestsPerSecond, int burst, MonotonicClock clock) {
        bucket = new TokenBucket(requestsPerSecond, burst, clock);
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

    /** Whether frames are dropped unread at {@code now} (after a BUSY or FAILURE; {@link Admission}). */
    public boolean quietAt(long now) {
        if (quiet && now - quietUntil >= 0) {
            quiet = false;
        }
        return quiet;
    }

    void quietUntil(long nanos) {
        quiet = true;
        quietUntil = nanos;
    }
}
