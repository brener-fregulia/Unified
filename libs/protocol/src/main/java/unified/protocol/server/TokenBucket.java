package unified.protocol.server;

import unified.protocol.MonotonicClock;
import unified.protocol.ProtocolException;

/**
 * A per-player request-rate limit: {@code rate} tokens per second, at most {@code burst} saved. Integer arithmetic on
 * nanoseconds of credit; a clock that goes backwards adds nothing. It limits how <em>often</em> a player may ask, not
 * how much CPU an answer costs (that is {@link TimeBudget}). Created only for a negotiated session.
 */
public final class TokenBucket {
    private final MonotonicClock clock;
    private final long nanosPerToken;
    private final long capacity;
    private long credit;
    private long last;

    public TokenBucket(int rate, int burst, MonotonicClock clock) {
        if (rate < 1 || burst < 1) {
            throw new ProtocolException(ProtocolException.Reason.BAD_VALUE, "bucket " + rate + "/" + burst);
        }
        this.clock = clock;
        this.nanosPerToken = 1_000_000_000L / rate;
        this.capacity = nanosPerToken * burst;
        this.credit = capacity;
        this.last = clock.nanos();
    }

    private void refill() {
        long now = clock.nanos();
        long elapsed = Math.max(0, now - last);
        last = Math.max(last, now);
        credit = Math.min(capacity, credit + Math.min(elapsed, capacity));
    }

    /** Takes one token if available. */
    public boolean tryAcquire() {
        refill();
        if (credit >= nanosPerToken) {
            credit -= nanosPerToken;
            return true;
        }
        return false;
    }

    /** Milliseconds until a token is available (0 when one is), rounded up. */
    public int millisUntilNext() {
        refill();
        long missing = Math.max(0, nanosPerToken - credit);
        return (int) ((missing + 999_999) / 1_000_000);
    }
}
