package unified.server.common.era;

import net.minecraft.world.entity.AgeableMob;

/** Before 26.1 no animal's age can be locked (version adapter). */
public final class AgeLock {
    private AgeLock() {}

    public static boolean locked(AgeableMob mob) {
        return false;
    }
}
