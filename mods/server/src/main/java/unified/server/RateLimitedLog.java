package unified.server;

import org.slf4j.Logger;
import unified.protocol.server.ValidationStep;

/**
 * Logging that a misbehaving client cannot turn into log spam: at most one warning per minute (the number suppressed
 * meanwhile is reported with the next one), and per-query rejections only when {@code diagnostics.log_rejections} is
 * on, without player names, at most one line per second.
 */
final class RateLimitedLog {
    static final long INTERVAL_NANOS = 60_000_000_000L;
    static final long REJECTION_INTERVAL_NANOS = 1_000_000_000L;

    private final Logger logger;
    private final boolean rejections;
    private long lastWarn = Long.MIN_VALUE / 2;
    private int suppressed;
    private long lastRejection = Long.MIN_VALUE / 2;
    private int suppressedRejections;

    RateLimitedLog(Logger logger, boolean rejections) {
        this.logger = logger;
        this.rejections = rejections;
    }

    void warn(String message, String player) {
        long now = System.nanoTime();
        if (now - lastWarn < INTERVAL_NANOS) {
            suppressed++;
            return;
        }
        lastWarn = now;
        if (suppressed > 0) {
            logger.warn(message + " ({} similar messages suppressed)", player, suppressed);
            suppressed = 0;
        } else {
            logger.warn(message, player);
        }
    }

    /** No player name: rejection diagnostics are counters of where queries stop, not a record of who asked. */
    void rejection(ValidationStep step) {
        if (!rejections || step == ValidationStep.RESPONSE) {
            return;
        }
        long now = System.nanoTime();
        if (now - lastRejection < REJECTION_INTERVAL_NANOS) {
            suppressedRejections++;
            return;
        }
        lastRejection = now;
        logger.info("Unified Server query stopped at {} ({} more rejections not logged)", step, suppressedRejections);
        suppressedRejections = 0;
    }
}
