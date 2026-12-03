package unified.qol.core.companion;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class RetryBackoffTest {
    @Test
    void consecutiveBusyRepliesBackOffExponentiallyUpToTheCap() {
        long[] expected = {50, 100, 200, 400, 800, 1600, 3200, 5000, 5000};
        for (int streak = 0; streak < expected.length; streak++) {
            assertEquals(expected[streak], RetryBackoff.afterBusy(50, streak), "streak " + streak);
        }
        assertEquals(5000, RetryBackoff.afterBusy(50, Integer.MAX_VALUE), "no overflow");
    }

    @Test
    void theServerHintIsAlwaysHonored() {
        assertEquals(250, RetryBackoff.afterBusy(250, 0), "a longer hint than the first step");
        assertEquals(60_000, RetryBackoff.afterBusy(60_000, 20), "a hint longer than the cap");
        assertEquals(50, RetryBackoff.afterBusy(0, 0), "never sooner than one tick");
    }
}
