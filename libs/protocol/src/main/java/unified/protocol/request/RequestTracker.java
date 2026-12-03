package unified.protocol.request;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import unified.protocol.MonotonicClock;
import unified.protocol.ProtocolLimits;

/**
 * Client-side request identity for one session: issues increasing request ids, remembers which {@link TargetKey} each
 * pending id was for, and classifies every response. Bounded to {@link ProtocolLimits#MAX_PENDING_REQUESTS} pending
 * ids (the oldest is forgotten) and to {@link ProtocolLimits#QUERY_TIMEOUT_MILLIS} per id. It is not a cache: what a
 * caller does with a {@link Match.Kind#STALE} response is its own decision. Single-threaded (the client thread); drop
 * it on disconnect.
 */
public final class RequestTracker {
    /** How a response relates to what the client is looking at now. */
    public record Match(Kind kind, TargetKey key) {
        public enum Kind {
            /** Pending and for the current target and generation: may be displayed. */
            CURRENT,
            /** Pending but for an earlier target or generation: must not be displayed. */
            STALE,
            /** Not pending (unknown, duplicate, timed out or evicted): ignore. */
            UNKNOWN
        }
    }

    private record Pending(TargetKey key, long issuedAt) {
    }

    private final MonotonicClock clock;
    private final Map<Integer, Pending> pending = new LinkedHashMap<>();
    private int nextId = 1;
    private TargetKey current;

    public RequestTracker(MonotonicClock clock) {
        this.clock = clock;
    }

    /** What the client is looking at now, or {@code null} for nothing. */
    public void observe(TargetKey key) {
        current = key;
    }

    public TargetKey current() {
        return current;
    }

    /** A fresh request id for a query about {@code key}. */
    public int issue(TargetKey key) {
        if (nextId == Integer.MAX_VALUE) {
            nextId = 1;
            pending.clear();
        }
        int id = nextId++;
        pending.put(id, new Pending(key, clock.nanos()));
        if (pending.size() > ProtocolLimits.MAX_PENDING_REQUESTS) {
            Iterator<Integer> eldest = pending.keySet().iterator();
            eldest.next();
            eldest.remove();
        }
        return id;
    }

    /** Classifies and consumes a response's request id (RESULT, BUSY or FAILURE). */
    public Match match(int requestId) {
        expire();
        Pending entry = pending.remove(requestId);
        if (entry == null) {
            return new Match(Match.Kind.UNKNOWN, null);
        }
        return new Match(entry.key().equals(current) ? Match.Kind.CURRENT : Match.Kind.STALE, entry.key());
    }

    /** Forgets pending ids older than the query timeout and returns their keys (the caller shows client-only lines). */
    public List<TargetKey> expire() {
        long now = clock.nanos();
        long timeout = ProtocolLimits.QUERY_TIMEOUT_MILLIS * 1_000_000L;
        List<TargetKey> expired = new ArrayList<>();
        Iterator<Pending> it = pending.values().iterator();
        while (it.hasNext()) {
            Pending entry = it.next();
            if (now - entry.issuedAt() >= timeout) {
                expired.add(entry.key());
                it.remove();
            }
        }
        return expired;
    }

    public int pendingCount() {
        return pending.size();
    }

    /** Dimension change or disconnect: nothing pending survives. */
    public void clear() {
        pending.clear();
        current = null;
    }
}
