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
 * Data of {@code unified:trial_spawner_cooldown}, schema 1: whether the trial spawner is in its cooldown state and, if
 * so, a {@link TimedSnapshot} of the remaining cooldown in the level's game time.
 *
 * <p>Wire layout: {@code bool coolingDown}, then the snapshot only when cooling down. At most 16 bytes.
 *
 * <p>Revision (same on every platform): {@code -1} when not cooling down, otherwise
 * {@code cooldownEndsAt * 2 + (frozen ? 1 : 0)}. While the end tick and the frozen flag stay the same, a client's
 * snapshot still describes the same cooldown even though its reference tick is older.
 */
public record TrialSpawnerCooldown(boolean coolingDown, TimedSnapshot snapshot) {
    public static final NamespacedId ID = Capabilities.TRIAL_SPAWNER_COOLDOWN;
    public static final int SCHEMA = 1;
    public static final Grant GRANT = new Grant(ID, SCHEMA, TargetKind.BLOCK);

    public TrialSpawnerCooldown {
        if (coolingDown != (snapshot != null)) {
            throw new ProtocolException(Reason.BAD_VALUE, "snapshot exactly when cooling down");
        }
        if (snapshot != null && snapshot.clock() != TimedSnapshot.Clock.LEVEL_GAME_TIME) {
            throw new ProtocolException(Reason.BAD_VALUE, "clock");
        }
    }

    public static TrialSpawnerCooldown notCoolingDown() {
        return new TrialSpawnerCooldown(false, null);
    }

    /**
     * @param gameTime the level's game time now
     * @param cooldownEndsAt the spawner's authoritative end tick, in the same game time
     * @param frozen whether the server's tick rate manager is frozen
     */
    public static TrialSpawnerCooldown coolingDown(long gameTime, long cooldownEndsAt, boolean frozen) {
        long remaining = Math.max(0, cooldownEndsAt - gameTime);
        return new TrialSpawnerCooldown(true, new TimedSnapshot(TimedSnapshot.Clock.LEVEL_GAME_TIME, gameTime,
                (int) Math.min(Integer.MAX_VALUE, remaining), frozen));
    }

    /** The provider revision described above. */
    public static Revision revision(boolean coolingDown, long cooldownEndsAt, boolean frozen) {
        return Revision.of(coolingDown ? cooldownEndsAt * 2 + (frozen ? 1 : 0) : -1);
    }

    public byte[] encode() {
        WireWriter out = new WireWriter(16);
        out.bool(coolingDown);
        if (coolingDown) {
            snapshot.write(out);
        }
        return out.toByteArray();
    }

    public static TrialSpawnerCooldown decode(byte[] data) {
        WireReader in = new WireReader(data);
        TrialSpawnerCooldown value = in.bool() ? new TrialSpawnerCooldown(true, TimedSnapshot.read(in))
                : notCoolingDown();
        in.end();
        return value;
    }
}
