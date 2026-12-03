package unified.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import unified.protocol.server.RequestBudget;
import unified.protocol.server.TimeBudget;
import unified.protocol.server.TokenBucket;

class RateLimitTest {
    final FakeClock clock = new FakeClock();

    @Test
    void bucketAllowsTheBurstThenTheSustainedRate() {
        TokenBucket bucket = new TokenBucket(4, 8, clock);
        for (int i = 0; i < 8; i++) {
            assertTrue(bucket.tryAcquire(), "burst " + i);
        }
        assertFalse(bucket.tryAcquire());
        assertEquals(250, bucket.millisUntilNext());
        clock.advanceMillis(249);
        assertFalse(bucket.tryAcquire());
        assertEquals(1, bucket.millisUntilNext());
        clock.advanceMillis(1);
        assertTrue(bucket.tryAcquire());
        assertFalse(bucket.tryAcquire());
    }

    @Test
    void bucketNeverSavesMoreThanTheBurst() {
        TokenBucket bucket = new TokenBucket(4, 8, clock);
        clock.advanceMillis(3_600_000);
        int granted = 0;
        while (bucket.tryAcquire()) {
            granted++;
        }
        assertEquals(8, granted);
    }

    @Test
    void sustainedRateOverTenSecondsIsFourPerSecondPlusBurst() {
        TokenBucket bucket = new TokenBucket(4, 8, clock);
        int granted = 0;
        for (int ms = 0; ms < 10_000; ms += 10) {
            if (bucket.tryAcquire()) {
                granted++;
            }
            clock.advanceMillis(10);
        }
        assertEquals(8 + 40 - 1, granted, "burst, then one token every 250 ms");
    }

    @Test
    void aClockGoingBackwardsAddsNothing() {
        clock.set(1_000_000_000L);
        TokenBucket bucket = new TokenBucket(4, 1, clock);
        assertTrue(bucket.tryAcquire());
        clock.set(0);
        assertFalse(bucket.tryAcquire());
        clock.set(1_000_000_000L + 250_000_000L);
        assertTrue(bucket.tryAcquire());
    }

    @Test
    void requestBudgetResetsLazilyPerTick() {
        RequestBudget budget = new RequestBudget(64);
        for (int i = 0; i < 64; i++) {
            assertTrue(budget.tryAcquire(10));
        }
        assertFalse(budget.tryAcquire(10));
        assertTrue(budget.tryAcquire(11));
    }

    @Test
    void timeBudgetIsCheckedBeforeWorkAndMayBeOvershotByOneQuery() {
        TimeBudget budget = new TimeBudget(500_000);
        assertTrue(budget.hasRemaining(1));
        budget.charge(1, 499_999);
        assertTrue(budget.hasRemaining(1), "still under: the next query may start");
        budget.charge(1, 300_000);
        assertEquals(799_999, budget.spent(1), "the started query is not interrupted");
        assertFalse(budget.hasRemaining(1));
        assertTrue(budget.hasRemaining(2));
        budget.charge(2, -5);
        assertEquals(0, budget.spent(2));
    }
}
