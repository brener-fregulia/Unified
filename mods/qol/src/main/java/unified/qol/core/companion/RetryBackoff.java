package unified.qol.core.companion;

/**
 * How long the client waits after BUSY replies (SC3). One BUSY honors the server's hint (at least
 * {@link #MIN_MILLIS}); each further consecutive BUSY doubles the wait up to {@link #MAX_MILLIS}, so a server that
 * stays overloaded sees fewer optional queries instead of a steady retry stream. Any answer resets the streak. The
 * server's own hint is always honored, even when it is longer than the cap.
 */
final class RetryBackoff {
    static final long MIN_MILLIS = 50;
    static final long MAX_MILLIS = 5_000;

    private RetryBackoff() {
    }

    /**
     * @param hintMillis the server's {@code retry_after_ms}
     * @param consecutiveBusy BUSY replies received in a row before this one (0 for the first)
     */
    static long afterBusy(int hintMillis, int consecutiveBusy) {
        long backoff = Math.min(MAX_MILLIS, MIN_MILLIS << Math.min(Math.max(consecutiveBusy, 0), 7));
        return Math.max(hintMillis, backoff);
    }
}
