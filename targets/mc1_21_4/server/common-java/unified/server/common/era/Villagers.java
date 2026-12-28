package unified.server.common.era;

import net.minecraft.world.entity.npc.VillagerData;
import net.minecraft.world.entity.npc.VillagerProfession;

/** A villager's profession (1.21.4). */
public final class Villagers {
    private Villagers() {
    }

    /** Whether the villager has a profession that trades. */
    public static boolean trades(VillagerData data) {
        return data.getProfession() != VillagerProfession.NONE && data.getProfession() != VillagerProfession.NITWIT;
    }
}
