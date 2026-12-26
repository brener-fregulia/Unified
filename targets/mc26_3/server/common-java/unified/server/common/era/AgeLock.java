package unified.server.common.era;

import net.minecraft.world.entity.AgeableMob;

/** Whether a baby never grows up (version adapter). */
public final class AgeLock {
    private AgeLock() {}

    public static boolean locked(AgeableMob mob) {
        return mob.isAgeLocked();
    }
}
