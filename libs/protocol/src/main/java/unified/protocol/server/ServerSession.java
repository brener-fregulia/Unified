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
    private List<Grant> grants;
    /** SC9.2: extensions this client declared in SCHEMAS (it receives their clientbound frames). */
    private final java.util.Set<unified.protocol.NamespacedId> declared = new java.util.HashSet<>();
    private boolean schemasReceived;
    private boolean accessOffered;

    boolean accessChanged(boolean allowed) {
        if (accessOffered == allowed) return false;
        accessOffered = allowed;
        return true;
    }
    /** SC9.2 OFFER_CHANGED pacing: at most one per second per session. */
    private long offerChangedAt = Long.MIN_VALUE;
    private boolean offerChangedPending;
    /** SC9.2 admin state: its own bucket (2/s, burst 4), one write per second, the last 16 results by request id. */
    private TokenBucket adminBucket;
    private long lastWriteAt = Long.MIN_VALUE;
    private int highestAdminId;
    private final java.util.LinkedHashMap<Integer, unified.protocol.message.Message.AdminResult> recent =
            new java.util.LinkedHashMap<>() {
                @Override
                protected boolean removeEldestEntry(
                        java.util.Map.Entry<Integer, unified.protocol.message.Message.AdminResult> eldest) {
                    return size() > ADMIN_REMEMBERED;
                }
            };
    public static final int ADMIN_REMEMBERED = 16;
    public static final int ADMIN_RATE = 2;
    public static final int ADMIN_BURST = 4;
    public static final long WRITE_INTERVAL_NANOS = 1_000_000_000L;
    public static final long OFFER_CHANGED_INTERVAL_NANOS = 1_000_000_000L;
    private final MonotonicClock clock;
    private TokenBucket bucket;
    private int malformed;
    private boolean closed;
    private long quietUntil;
    private boolean quiet;

    private ServerSession(Welcome welcome, MonotonicClock clock) {
        this.id = welcome.sessionId();
        this.protocol = welcome.protocol();
        this.grants = welcome.grants();
        accessOffered = granted(unified.protocol.Capabilities.SHULKER_ACCESS);
        this.bucket = new TokenBucket(welcome.limits().requestsPerSecond(), welcome.limits().burst(), clock);
        this.clock = clock;
    }

    /** SC9.2: the grants of a WELCOME answering SCHEMAS replace the indices (same session id). */
    void regrant(List<Grant> grants) {
        this.grants = List.copyOf(grants);
    }

    /** Whether this session negotiated the extension (or provider) with this id. */
    public boolean granted(unified.protocol.NamespacedId id) {
        for (Grant grant : grants) {
            if (grant.id().equals(id)) {
                return true;
            }
        }
        return false;
    }

    /** SC9.2: SCHEMAS is accepted at most once after each WELCOME; returns false for a second one. */
    boolean acceptSchemas() {
        if (schemasReceived) {
            return false;
        }
        schemasReceived = true;
        return true;
    }

    void declare(unified.protocol.NamespacedId extension) {
        declared.add(extension);
    }

    /** Whether the client declared (in SCHEMAS) that it uses this extension's clientbound frames. */
    public boolean declared(unified.protocol.NamespacedId extension) {
        return declared.contains(extension);
    }

    /** OFFER_CHANGED pacing: true when one may be sent now (and records it); otherwise marks it pending. */
    boolean offerChangedNow(long now) {
        if (offerChangedAt != Long.MIN_VALUE && now - offerChangedAt < OFFER_CHANGED_INTERVAL_NANOS) {
            offerChangedPending = true;
            return false;
        }
        offerChangedAt = now;
        offerChangedPending = false;
        return true;
    }

    /** A pending OFFER_CHANGED whose interval has passed (and records it as sent). */
    boolean offerChangedDue(long now) {
        if (!offerChangedPending || now - offerChangedAt < OFFER_CHANGED_INTERVAL_NANOS) {
            return false;
        }
        offerChangedAt = now;
        offerChangedPending = false;
        return true;
    }

    boolean offerChangedPending() {
        return offerChangedPending;
    }

        TokenBucket adminBucket() {
        if (adminBucket == null) {
            adminBucket = new TokenBucket(ADMIN_RATE, ADMIN_BURST, clock);
        }
        return adminBucket;
    }

    boolean writeAllowed(long now) {
        return lastWriteAt == Long.MIN_VALUE || now - lastWriteAt >= WRITE_INTERVAL_NANOS;
    }

    void wrote(long now) {
        lastWriteAt = now;
    }

    unified.protocol.message.Message.AdminResult remembered(int requestId) {
        return recent.get(requestId);
    }

    int highestAdminId() {
        return highestAdminId;
    }

    void remember(unified.protocol.message.Message.AdminResult result) {
        recent.put(result.requestId(), result);
        highestAdminId = Math.max(highestAdminId, result.requestId());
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
