package unified.server.common.era;

import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/** A villager's profession (version adapter). */
public final class Villagers {
    private Villagers() {
    }

    /** Whether the villager has a profession that trades. */
    public static boolean trades(VillagerData data) {
        return !data.profession().is(VillagerProfession.NONE) && !data.profession().is(VillagerProfession.NITWIT);
    }
}
