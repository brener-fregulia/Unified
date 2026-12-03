package unified.server.gametest;

import unified.protocol.MonotonicClock;

/** A clock the test advances by hand, for token buckets and quiet windows (game-test ticks run unpaced). */
final class ManualClock implements MonotonicClock {
    private long nanos = 1_000_000_000L;

    @Override
    public long nanos() {
        return nanos;
    }

    void advanceMillis(long millis) {
        nanos += millis * 1_000_000L;
    }
}
