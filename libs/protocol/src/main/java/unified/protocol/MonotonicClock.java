package unified.protocol;

/** A monotonic nanosecond clock, injectable for deterministic tests. Never wall-clock time. */
@FunctionalInterface
public interface MonotonicClock {
    long nanos();

    static MonotonicClock system() {
        return System::nanoTime;
    }
}
