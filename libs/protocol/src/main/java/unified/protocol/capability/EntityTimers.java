package unified.protocol.capability;

import unified.protocol.Capabilities;
import unified.protocol.NamespacedId;
import unified.protocol.ProtocolException;
import unified.protocol.ProtocolException.Reason;
import unified.protocol.Revision;
import unified.protocol.TargetKind;
import unified.protocol.message.Grant;
import unified.protocol.time.TimedSnapshot;
import unified.protocol.wire.WireReader;
import unified.protocol.wire.WireWriter;

/**
 * Data of {@code unified:entity_timers}, schema 1 (TI-E1; TI-D2 §5.3): a {@code u8} presence mask, then each present
 * field in bit order. Snapshots are in the level's game time; an absent field is unknown or not applicable, never zero.
 *
 * <pre>
 * bit 0 grow_up        TS  remaining ticks until a baby grows up (only when it can age)
 * bit 1 breed_cooldown TS  remaining breeding cooldown of an adult animal
 * bit 2 in_love        TS  remaining love-mode ticks
 * bit 3 conversion     TS  zombie villager conversion: an UPPER BOUND (iron bars and beds speed it up at random)
 * bit 4 lay            TS  chicken's next egg or armadillo's next scute (the entity type tells which)
 * bit 5 restocks_today u8  villager restocks since its last day check
 * bit 6 age_locked     -   flag only
 * bit 7                    reserved, must be 0
 * </pre>
 *
 * <p>Revision: FNV-1a of a time-independent form, as {@link BlockProgress}: a counting snapshot contributes its end tick,
 * a frozen one its remaining ticks.
 */
public record EntityTimers(TimedSnapshot growUp, TimedSnapshot breedCooldown, TimedSnapshot inLove,
        TimedSnapshot conversion, TimedSnapshot lay, int restocksToday, boolean ageLocked) {
    public static final NamespacedId ID = Capabilities.ENTITY_TIMERS;
    public static final int SCHEMA = 1;
    public static final Grant GRANT = new Grant(ID, SCHEMA, TargetKind.ENTITY);
    public static final int MAX_BYTES = 1 + 5 * 15 + 1;
    /** {@link #restocksToday} when absent. */
    public static final int NO_RESTOCKS = -1;

    public EntityTimers {
        if (restocksToday < NO_RESTOCKS || restocksToday > 255) {
            throw new ProtocolException(Reason.BAD_VALUE, "restocks");
        }
        for (TimedSnapshot s : new TimedSnapshot[] {growUp, breedCooldown, inLove, conversion, lay}) {
            if (s != null && s.clock() != TimedSnapshot.Clock.LEVEL_GAME_TIME) {
                throw new ProtocolException(Reason.BAD_VALUE, "clock");
            }
        }
    }

    public static EntityTimers none() {
        return new EntityTimers(null, null, null, null, null, NO_RESTOCKS, false);
    }

    public boolean isEmpty() {
        return equals(none());
    }

    public static TimedSnapshot at(long gameTime, int remaining, boolean frozen) {
        return new TimedSnapshot(TimedSnapshot.Clock.LEVEL_GAME_TIME, gameTime, Math.max(0, remaining), frozen);
    }

    private TimedSnapshot[] snapshots() {
        return new TimedSnapshot[] {growUp, breedCooldown, inLove, conversion, lay};
    }

    private int mask() {
        int mask = 0;
        TimedSnapshot[] s = snapshots();
        for (int i = 0; i < s.length; i++) {
            if (s[i] != null) {
                mask |= 1 << i;
            }
        }
        if (restocksToday != NO_RESTOCKS) {
            mask |= 1 << 5;
        }
        if (ageLocked) {
            mask |= 1 << 6;
        }
        return mask;
    }

    private byte[] write(boolean stable) {
        WireWriter out = new WireWriter(MAX_BYTES);
        out.u8(mask());
        for (TimedSnapshot s : snapshots()) {
            if (s == null) {
                continue;
            }
            if (stable) {
                out.i64(s.frozen() ? s.remainingTicks() : s.referenceTick() + s.remainingTicks()).u8(s.frozen() ? 1 : 0);
            } else {
                s.write(out);
            }
        }
        if (restocksToday != NO_RESTOCKS) {
            out.u8(restocksToday);
        }
        return out.toByteArray();
    }

    public byte[] encode() {
        return write(false);
    }

    public Revision revision() {
        return Revision.of(ShulkerBoxSummary.fingerprint(write(true)));
    }

    public static EntityTimers decode(byte[] data) {
        WireReader in = new WireReader(data);
        int mask = in.u8();
        if ((mask & 0x80) != 0) {
            throw new ProtocolException(Reason.BAD_VALUE, "reserved bit");
        }
        TimedSnapshot[] s = new TimedSnapshot[5];
        for (int i = 0; i < 5; i++) {
            if ((mask & (1 << i)) != 0) {
                s[i] = TimedSnapshot.read(in);
            }
        }
        int restocks = (mask & (1 << 5)) != 0 ? in.u8() : NO_RESTOCKS;
        in.end();
        return new EntityTimers(s[0], s[1], s[2], s[3], s[4], restocks, (mask & (1 << 6)) != 0);
    }
}
