package unified.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import unified.protocol.server.RateLimitedLog;
import unified.protocol.server.ValidationStep;

/** Abusive traffic cannot turn into log volume (SC3 security review), on every platform. */
class RateLimitedLogTest {
    private final List<String> lines = new ArrayList<>();
    private final FakeClock clock = new FakeClock();

    private RateLimitedLog log(boolean rejections) {
        return new RateLimitedLog(new RateLimitedLog.Sink() {
            @Override
            public void warn(String line) {
                lines.add("warn " + line);
            }

            @Override
            public void info(String line) {
                lines.add("info " + line);
            }
        }, rejections, clock);
    }

    @Test
    void warningsAreLimitedToOnePerIntervalAndCountTheRest() {
        RateLimitedLog log = log(false);
        for (int i = 0; i < 100_000; i++) {
            log.warn("Closed the Unified Server session of {} after repeated malformed frames", "Player" + i);
        }
        assertEquals(1, lines.size(), "one warning per minute, whatever the traffic");
        clock.advanceMillis(60_000);
        log.warn("Closed the Unified Server session of {} after repeated malformed frames", "Alex");
        assertEquals("warn Closed the Unified Server session of Alex after repeated malformed frames"
                + " (99999 similar messages suppressed)", lines.get(1));
    }

    @Test
    void warningsNameThePlayerButNoPayload() {
        log(false).warn("Closed the Unified Server session of {} after repeated malformed frames", "Alex");
        assertEquals(List.of("warn Closed the Unified Server session of Alex after repeated malformed frames"), lines);
    }

    @Test
    void rejectionsAreSilentUnlessEnabledAndNeverNamePlayers() {
        log(false).rejection(ValidationStep.REACH);
        assertEquals(List.of(), lines, "off by default");
        RateLimitedLog log = log(true);
        log.rejection(ValidationStep.RESPONSE);
        assertEquals(List.of(), lines, "answered queries are not logged");
        for (int i = 0; i < 100_000; i++) {
            log.rejection(ValidationStep.REACH);
        }
        assertEquals(1, lines.size(), "at most one rejection line per second");
        assertFalse(lines.getFirst().contains("Alex"));
    }
}
