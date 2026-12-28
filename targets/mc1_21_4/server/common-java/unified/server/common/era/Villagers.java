package unified.server.common.era;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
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

    /** The name of the villager's profession, or null when it has none; as vanilla names the villager. */
    public static Component name(VillagerData data) {
        return data.getProfession() == VillagerProfession.NONE ? null
                : Component.translatable(EntityType.VILLAGER.getDescriptionId() + "."
                        + BuiltInRegistries.VILLAGER_PROFESSION.getKey(data.getProfession()).getPath());
    }

    public static int level(VillagerData data) {
        return data.getLevel();
    }
}
