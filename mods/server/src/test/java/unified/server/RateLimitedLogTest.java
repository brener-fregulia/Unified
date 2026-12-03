package unified.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import unified.protocol.server.ValidationStep;

/** Abusive traffic cannot turn into log volume (SC3 security review). */
class RateLimitedLogTest {
    private final List<String> lines = new ArrayList<>();

    private Logger recording() {
        return (Logger) Proxy.newProxyInstance(Logger.class.getClassLoader(), new Class<?>[] {Logger.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("warn") || method.getName().equals("info")) {
                        lines.add(method.getName() + " " + Arrays.toString(args));
                    }
                    return method.getReturnType() == boolean.class ? Boolean.TRUE : null;
                });
    }

    @Test
    void warningsAreLimitedToOnePerInterval() {
        RateLimitedLog log = new RateLimitedLog(recording(), false);
        for (int i = 0; i < 100_000; i++) {
            log.warn("Closed the Unified Server session of {} after repeated malformed frames", "Player" + i);
        }
        assertEquals(1, lines.size(), "one warning per minute, whatever the traffic");
    }

    @Test
    void warningsNameThePlayerButNoPayload() {
        RateLimitedLog log = new RateLimitedLog(recording(), false);
        log.warn("Closed the Unified Server session of {} after repeated malformed frames", "Alex");
        assertEquals(List.of("warn [Closed the Unified Server session of {} after repeated malformed frames, Alex]"),
                lines);
    }

    @Test
    void rejectionsAreSilentUnlessEnabledAndNeverNamePlayers() {
        new RateLimitedLog(recording(), false).rejection(ValidationStep.REACH);
        assertEquals(List.of(), lines, "off by default");
        RateLimitedLog log = new RateLimitedLog(recording(), true);
        log.rejection(ValidationStep.RESPONSE);
        assertEquals(List.of(), lines, "answered queries are not logged");
        for (int i = 0; i < 100_000; i++) {
            log.rejection(ValidationStep.REACH);
        }
        assertEquals(1, lines.size(), "at most one rejection line per second");
        assertFalse(lines.getFirst().contains("Alex"));
    }
}
