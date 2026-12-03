package unified.protocol.time;

import unified.protocol.ProtocolException;
import unified.protocol.ProtocolException.Reason;
import unified.protocol.wire.WireReader;
import unified.protocol.wire.WireWriter;

/**
 * A server-side reading of a countdown, for future time-dependent providers (trial spawner cooldown first): the
 * remaining ticks <em>at</em> a reference tick of a named clock, plus whether that clock was frozen. It is a snapshot,
 * not a synchronized timer: the client may extrapolate with its own copy of the same clock and must re-query when the
 * estimate runs out, the clock looks inconsistent, or a synced change of the target is observed.
 *
 * <p>Wire layout (part of a provider's answer data): {@code u8 clock}, {@code i64 referenceTick},
 * {@code varint remainingTicks}, {@code u8 flags} (bit 0 = frozen; other bits must be 0).
 */
public record TimedSnapshot(Clock clock, long referenceTick, int remainingTicks, boolean frozen) {
    /**
     * Client clock values this far behind the reference still count as "no time elapsed": the client's copy of the
     * clock trails the server's by network latency and the server's periodic time sync (1 s).
     */
    public static final long BEHIND_TOLERANCE_TICKS = 40;

    /**
     * Which clock the ticks belong to. Only one in V1: the target level's game time, which the server advances once per
     * processed tick and syncs to clients. It is neither wall-clock time nor one of Minecraft 26.3's world clocks
     * ({@code /time} changes those, not game time).
     */
    public enum Clock {
        LEVEL_GAME_TIME(1);

        private final int code;

        Clock(int code) {
            this.code = code;
        }

        public int code() {
            return code;
        }

        static Clock byCode(int code) {
            for (Clock clock : values()) {
                if (clock.code == code) {
                    return clock;
                }
            }
            throw new ProtocolException(Reason.BAD_ENUM, "clock " + code);
        }
    }

    /** What a client may display. */
    public record Estimate(Kind kind, long remainingTicks) {
        public enum Kind {
            /** Still counting: {@code remainingTicks} is an extrapolation from the snapshot. */
            COUNTING,
            /** The server's clock was frozen at the reading; the value does not advance until a new reading. */
            FROZEN,
            /** The countdown has reached zero by the client's clock; re-query before claiming anything. */
            ELAPSED,
            /** The client's clock is behind the reference beyond tolerance (other level, restart, rollback). */
            INCONSISTENT
        }
    }

    public TimedSnapshot {
        if (clock == null || remainingTicks < 0) {
            throw new ProtocolException(Reason.BAD_VALUE, "timed snapshot");
        }
    }

    /**
     * @param observedTick the client's current value of the same clock (the target level's synced game time)
     */
    public Estimate estimate(long observedTick) {
        long elapsed = observedTick - referenceTick;
        if (elapsed < -BEHIND_TOLERANCE_TICKS) {
            return new Estimate(Estimate.Kind.INCONSISTENT, 0);
        }
        if (frozen) {
            return new Estimate(Estimate.Kind.FROZEN, remainingTicks);
        }
        long left = remainingTicks - Math.max(0, elapsed);
        return left > 0 ? new Estimate(Estimate.Kind.COUNTING, left) : new Estimate(Estimate.Kind.ELAPSED, 0);
    }

    public void write(WireWriter out) {
        out.u8(clock.code()).i64(referenceTick).varint(remainingTicks).u8(frozen ? 1 : 0);
    }

    public static TimedSnapshot read(WireReader in) {
        Clock clock = Clock.byCode(in.u8());
        long reference = in.i64();
        int remaining = in.varint();
        int flags = in.u8();
        if ((flags & ~1) != 0) {
            throw new ProtocolException(Reason.BAD_VALUE, "flags " + flags);
        }
        return new TimedSnapshot(clock, reference, remaining, (flags & 1) != 0);
    }
}
