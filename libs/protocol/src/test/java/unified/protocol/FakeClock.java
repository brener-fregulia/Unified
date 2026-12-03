package unified.protocol;

/** A manual monotonic clock for deterministic tests. */
public final class FakeClock implements MonotonicClock {
    private long nanos;

    @Override
    public long nanos() {
        return nanos;
    }

    public void advanceMillis(long millis) {
        nanos += millis * 1_000_000L;
    }

    public void set(long nanos) {
        this.nanos = nanos;
    }
}
