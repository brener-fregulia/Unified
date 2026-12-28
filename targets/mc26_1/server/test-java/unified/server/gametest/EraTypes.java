package unified.server.gametest;

import net.minecraft.world.entity.EntityType;

/** 26.1.x: the entity type constants are on EntityType itself (MV2.3 test adapter). */
final class EraTypes {
    static final EntityType<net.minecraft.world.entity.animal.armadillo.Armadillo> ARMADILLO =
            EntityType.ARMADILLO;
    static final EntityType<net.minecraft.world.entity.animal.bee.Bee> BEE =
            EntityType.BEE;
    static final EntityType<net.minecraft.world.entity.animal.chicken.Chicken> CHICKEN =
            EntityType.CHICKEN;
    static final EntityType<net.minecraft.world.entity.animal.cow.Cow> COW =
            EntityType.COW;
    static final EntityType<net.minecraft.world.entity.animal.equine.Horse> HORSE =
            EntityType.HORSE;
    static final EntityType<net.minecraft.world.entity.animal.pig.Pig> PIG =
            EntityType.PIG;
    static final EntityType<net.minecraft.world.entity.npc.villager.Villager> VILLAGER =
            EntityType.VILLAGER;
    static final EntityType<net.minecraft.world.entity.animal.wolf.Wolf> WOLF =
            EntityType.WOLF;
    static final EntityType<net.minecraft.world.entity.monster.zombie.Zombie> ZOMBIE =
            EntityType.ZOMBIE;
    static final EntityType<net.minecraft.world.entity.monster.zombie.ZombieVillager> ZOMBIE_VILLAGER =
            EntityType.ZOMBIE_VILLAGER;

    private EraTypes() {}

    static void farmer(net.minecraft.world.entity.npc.villager.Villager villager) {
        villager.setVillagerData(villager.getVillagerData().withProfession(villager.level().registryAccess(),
                net.minecraft.world.entity.npc.villager.VillagerProfession.FARMER));
    }
}
