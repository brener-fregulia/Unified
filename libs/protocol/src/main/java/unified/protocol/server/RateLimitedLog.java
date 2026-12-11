package unified.protocol.server;

import unified.protocol.MonotonicClock;

/**
 * Logging that a misbehaving client cannot turn into log spam, for every server adapter: at most one warning per
 * minute (the number suppressed meanwhile is reported with the next one), and per-query rejections only when
 * {@code diagnostics.log_rejections} is on, without player names, at most one line per second. Warnings may name the
 * player but never carry payloads or provider data (SC3, approved 2026-12-03). Server thread only.
 */
public final class RateLimitedLog {
    /** Where the lines go: the platform's logger. Called only for lines actually written. */
    public interface Sink {
        void warn(String line);

        void info(String line);
    }

    public static final long INTERVAL_NANOS = 60_000_000_000L;
    public static final long REJECTION_INTERVAL_NANOS = 1_000_000_000L;

    private final Sink sink;
    private boolean rejections;
    private final MonotonicClock clock;
    private boolean warned;
    private long lastWarn;
    private int suppressed;
    private boolean rejected;
    private long lastRejection;
    private int suppressedRejections;

    public RateLimitedLog(Sink sink, boolean rejections, MonotonicClock clock) {
        this.sink = sink;
        this.rejections = rejections;
        this.clock = clock;
    }

    /** {@code diagnostics.log_rejections} changed live (SC9.1). */
    public void rejections(boolean on) {
        rejections = on;
    }

    /** @param template a message with one {@code {}} for the player's name */
    public void warn(String template, String player) {
        long now = clock.nanos();
        if (warned && now - lastWarn < INTERVAL_NANOS) {
            suppressed++;
            return;
        }
        warned = true;
        lastWarn = now;
        String line = template.replace("{}", player);
        if (suppressed > 0) {
            line += " (" + suppressed + " similar messages suppressed)";
            suppressed = 0;
        }
        sink.warn(line);
    }

    /** No player name: rejection diagnostics are counters of where queries stop, not a record of who asked. */
    public void rejection(ValidationStep step) {
        if (!rejections || step == ValidationStep.RESPONSE) {
            return;
        }
        long now = clock.nanos();
        if (rejected && now - lastRejection < REJECTION_INTERVAL_NANOS) {
            suppressedRejections++;
            return;
        }
        rejected = true;
        lastRejection = now;
        sink.info("Unified Server query stopped at " + step + " (" + suppressedRejections
                + " more rejections not logged)");
        suppressedRejections = 0;
    }
}
