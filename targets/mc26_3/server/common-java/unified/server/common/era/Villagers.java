package unified.server.common.era;

import net.minecraft.network.chat.Component;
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

    /** The name of the villager's profession, or null when it has none. */
    public static Component name(VillagerData data) {
        return data.profession().is(VillagerProfession.NONE) ? null : data.profession().value().name();
    }

    public static int level(VillagerData data) {
        return data.level();
    }
}
