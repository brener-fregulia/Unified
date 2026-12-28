package unified.server.gametest;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;

/** The entity type constants, in a class of their own since 26.2 (MV2.3 test adapter). */
final class EraTypes {
    static final EntityType<net.minecraft.world.entity.animal.armadillo.Armadillo> ARMADILLO =
            EntityTypes.ARMADILLO;
    static final EntityType<net.minecraft.world.entity.animal.bee.Bee> BEE =
            EntityTypes.BEE;
    static final EntityType<net.minecraft.world.entity.animal.chicken.Chicken> CHICKEN =
            EntityTypes.CHICKEN;
    static final EntityType<net.minecraft.world.entity.animal.cow.Cow> COW =
            EntityTypes.COW;
    static final EntityType<net.minecraft.world.entity.animal.equine.Horse> HORSE =
            EntityTypes.HORSE;
    static final EntityType<net.minecraft.world.entity.animal.pig.Pig> PIG =
            EntityTypes.PIG;
    static final EntityType<net.minecraft.world.entity.npc.villager.Villager> VILLAGER =
            EntityTypes.VILLAGER;
    static final EntityType<net.minecraft.world.entity.animal.wolf.Wolf> WOLF =
            EntityTypes.WOLF;
    static final EntityType<net.minecraft.world.entity.monster.zombie.Zombie> ZOMBIE =
            EntityTypes.ZOMBIE;
    static final EntityType<net.minecraft.world.entity.monster.zombie.ZombieVillager> ZOMBIE_VILLAGER =
            EntityTypes.ZOMBIE_VILLAGER;

    private EraTypes() {}

    static void farmer(net.minecraft.world.entity.npc.villager.Villager villager) {
        villager.setVillagerData(villager.getVillagerData().withProfession(villager.level().registryAccess(),
                net.minecraft.world.entity.npc.villager.VillagerProfession.FARMER));
    }
}
