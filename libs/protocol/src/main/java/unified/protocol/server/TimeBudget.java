package unified.protocol.server;

import unified.protocol.ProtocolException;

/**
 * Aggregate optional processing time per server tick, measured by the caller. A target, not a guarantee: it is checked
 * before a query starts and cannot interrupt one, so a tick may exceed it by at most one query's cost. Once spent,
 * further queries in that tick are refused (BUSY) instead of extending the tick. Resets lazily per tick number.
 */
public final class TimeBudget {
    private final long nanosPerTick;
    private long tick = Long.MIN_VALUE;
    private long spent;

    public TimeBudget(long nanosPerTick) {
        if (nanosPerTick < 1) {
            throw new ProtocolException(ProtocolException.Reason.BAD_VALUE, "time budget " + nanosPerTick);
        }
        this.nanosPerTick = nanosPerTick;
    }

    private void roll(long currentTick) {
        if (currentTick != tick) {
            tick = currentTick;
            spent = 0;
        }
    }

    public boolean hasRemaining(long currentTick) {
        roll(currentTick);
        return spent < nanosPerTick;
    }

    public void charge(long currentTick, long nanos) {
        roll(currentTick);
        spent += Math.max(0, nanos);
    }

    public long spent(long currentTick) {
        roll(currentTick);
        return spent;
    }
}
