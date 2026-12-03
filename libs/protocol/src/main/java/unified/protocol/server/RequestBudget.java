package unified.protocol.server;

import unified.protocol.ProtocolException;

/**
 * A global count of queries processed per server tick. The tick number comes from the adapter at call time, so the
 * budget resets lazily: no tick hook, no scheduler. Counting requests does not bound their CPU cost; see
 * {@link TimeBudget}.
 */
public final class RequestBudget {
    private final int perTick;
    private long tick = Long.MIN_VALUE;
    private int used;

    public RequestBudget(int perTick) {
        if (perTick < 1) {
            throw new ProtocolException(ProtocolException.Reason.BAD_VALUE, "budget " + perTick);
        }
        this.perTick = perTick;
    }

    public boolean tryAcquire(long currentTick) {
        if (currentTick != tick) {
            tick = currentTick;
            used = 0;
        }
        if (used >= perTick) {
            return false;
        }
        used++;
        return true;
    }
}
