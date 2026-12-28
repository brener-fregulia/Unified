package unified.server.gametest;

import net.minecraft.world.entity.EntityType;

/** 1.21.4: the entity types and the villager data of these tests. */
final class EraTypes {
    static final EntityType<net.minecraft.world.entity.animal.armadillo.Armadillo> ARMADILLO =
            EntityType.ARMADILLO;
    static final EntityType<net.minecraft.world.entity.animal.Bee> BEE =
            EntityType.BEE;
    static final EntityType<net.minecraft.world.entity.animal.Chicken> CHICKEN =
            EntityType.CHICKEN;
    static final EntityType<net.minecraft.world.entity.animal.Cow> COW =
            EntityType.COW;
    static final EntityType<net.minecraft.world.entity.animal.horse.Horse> HORSE =
            EntityType.HORSE;
    static final EntityType<net.minecraft.world.entity.animal.Pig> PIG =
            EntityType.PIG;
    static final EntityType<net.minecraft.world.entity.npc.Villager> VILLAGER =
            EntityType.VILLAGER;
    static final EntityType<net.minecraft.world.entity.animal.Wolf> WOLF =
            EntityType.WOLF;
    static final EntityType<net.minecraft.world.entity.monster.Zombie> ZOMBIE =
            EntityType.ZOMBIE;
    static final EntityType<net.minecraft.world.entity.monster.ZombieVillager> ZOMBIE_VILLAGER =
            EntityType.ZOMBIE_VILLAGER;

    private EraTypes() {}

    static void farmer(net.minecraft.world.entity.npc.Villager villager) {
        villager.setVillagerData(villager.getVillagerData().setProfession(
                net.minecraft.world.entity.npc.VillagerProfession.FARMER));
    }
}
