package unified.qol.core.companion;

/**
 * How long the client waits after BUSY replies (SC3, SC3.1). One BUSY honors the server's hint (at least
 * {@link #MIN_MILLIS}); each further consecutive BUSY doubles the wait up to {@link #MAX_MILLIS}, so a server that
 * stays overloaded sees fewer optional queries instead of a steady retry stream. The server's own hint is always
 * honored, even when it is longer than the cap. Any RESULT resets the streak.
 *
 * <p>The wait applies to the whole connection, not only to the target that was refused: since SC3.1 the server drops
 * every frame of a session, unread, until its hint has passed (Q-SC13), so a query for another target sent meanwhile
 * would only time out. Client thread only.
 */
final class RetryBackoff {
    static final long MIN_MILLIS = 50;
    static final long MAX_MILLIS = 5_000;

    private int streak;
    private long until;
    private boolean waiting;

    /**
     * @param hintMillis the server's {@code retry_after_ms}
     * @param consecutiveBusy BUSY replies received in a row before this one (0 for the first)
     */
    static long afterBusy(int hintMillis, int consecutiveBusy) {
        long backoff = Math.min(MAX_MILLIS, MIN_MILLIS << Math.min(Math.max(consecutiveBusy, 0), 7));
        return Math.max(hintMillis, backoff);
    }

    /** A BUSY arrived at {@code nowNanos}: returns the wait in milliseconds; nothing is sent before it ends. */
    long onBusy(int hintMillis, long nowNanos) {
        long millis = afterBusy(hintMillis, streak++);
        until = nowNanos + millis * 1_000_000L;
        waiting = true;
        return millis;
    }

    /** A RESULT arrived: the server is answering again. */
    void onResult() {
        streak = 0;
    }

    /** Whether a query may be sent at {@code nowNanos}. */
    boolean allows(long nowNanos) {
        if (waiting && nowNanos - until >= 0) {
            waiting = false;
        }
        return !waiting;
    }

    /** New connection or session end: nothing carries over. */
    void reset() {
        streak = 0;
        waiting = false;
    }
}
