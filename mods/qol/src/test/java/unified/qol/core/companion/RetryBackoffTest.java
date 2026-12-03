package unified.qol.core.companion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @Test
    void aBusyHoldsEveryQueryUntilTheWaitEnds() {
        RetryBackoff backoff = new RetryBackoff();
        assertTrue(backoff.allows(0));
        assertEquals(250, backoff.onBusy(250, 0));
        assertFalse(backoff.allows(249_999_999L), "no query for any target during the wait");
        assertTrue(backoff.allows(250_000_000L));
        assertEquals(100, backoff.onBusy(50, 1_000_000_000L), "second BUSY in a row doubles");
    }

    @Test
    void aResultResetsTheStreakAndAReconnectResetsEverything() {
        RetryBackoff backoff = new RetryBackoff();
        backoff.onBusy(50, 0);
        backoff.onBusy(50, 0);
        backoff.onBusy(50, 0);
        assertEquals(400, backoff.onBusy(50, 0), "fourth in a row");
        backoff.onResult();
        assertEquals(50, backoff.onBusy(50, 0), "streak reset by an answer");
        backoff.reset();
        assertTrue(backoff.allows(0), "a new connection waits for nothing");
        assertEquals(50, backoff.onBusy(50, 0));
    }
}
