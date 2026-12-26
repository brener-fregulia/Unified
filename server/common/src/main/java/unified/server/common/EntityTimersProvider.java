package unified.server.common;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.armadillo.Armadillo;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.storage.TagValueOutput;
import unified.protocol.capability.EntityTimers;
import unified.protocol.server.Extracted;
import unified.protocol.time.TimedSnapshot;

/**
 * {@code unified:entity_timers} (TI-E1) on vanilla servers: Fabric dedicated and the integrated host. Read-only, server
 * thread only, from an already validated loaded entity. Public getters where vanilla has them ({@code getAge},
 * {@code canAgeUp}, {@code isAgeLocked}, {@code getInLoveTime}, {@code eggTime}); the three private counters
 * (zombie villager conversion, armadillo scute, villager restocks) are read from the entity's own in-memory save output
 * ({@code ConversionTime}, {@code scute_time}, {@code RestocksToday}), never sent as such.
 *
 * <p>Vanilla semantics (26.3 and 26.4 bytecode): a baby's age rises by one per tick only while {@code canAgeUp()}
 * (not age-locked); an adult's positive age (breeding cooldown) falls by one per tick; love falls by one per tick; a
 * chicken's egg timer falls only while alive, adult and not a jockey; an armadillo's scute timer while alive; a zombie
 * villager's conversion falls by one or more per tick (iron bars and beds), so it is an upper bound.
 */
final class EntityTimersProvider {
    private EntityTimersProvider() {
    }

    static boolean eligible(Entity entity) {
        return entity instanceof AgeableMob || entity instanceof ZombieVillager;
    }

    static Extracted read(ServerLevel level, Entity entity) {
        EntityTimers timers = timers(level, entity);
        return new Extracted(timers.revision(), timers.encode());
    }

    static EntityTimers timers(ServerLevel level, Entity entity) {
        long now = level.getGameTime();
        boolean frozen = level.tickRateManager().isFrozen() && !level.tickRateManager().isSteppingForward();
        TimedSnapshot growUp = null;
        TimedSnapshot breed = null;
        TimedSnapshot love = null;
        TimedSnapshot conversion = null;
        TimedSnapshot lay = null;
        int restocks = EntityTimers.NO_RESTOCKS;
        boolean locked = false;
        if (entity instanceof AgeableMob mob) {
            locked = unified.server.common.era.AgeLock.locked(mob);
            int age = mob.getAge();
            if (mob.isBaby() && !locked && age < 0) {
                growUp = EntityTimers.at(now, -age, frozen);
            }
            if (entity instanceof Animal animal) {
                if (!mob.isBaby() && age > 0) {
                    breed = EntityTimers.at(now, age, frozen);
                }
                if (animal.getInLoveTime() > 0) {
                    love = EntityTimers.at(now, animal.getInLoveTime(), frozen);
                }
            }
        }
        if (entity instanceof Chicken chicken && chicken.isAlive() && !chicken.isBaby() && !chicken.isChickenJockey()
                && chicken.eggTime > 0) {
            lay = EntityTimers.at(now, chicken.eggTime, frozen);
        }
        if (entity instanceof Armadillo armadillo && armadillo.isAlive()) {
            int scute = saved(level, armadillo).getIntOr("scute_time", 0);
            if (scute > 0) {
                lay = EntityTimers.at(now, scute, frozen);
            }
        }
        if (entity instanceof ZombieVillager zombie && zombie.isConverting()) {
            int time = saved(level, zombie).getIntOr("ConversionTime", -1);
            if (time > 0) {
                conversion = EntityTimers.at(now, time, frozen);
            }
        }
        if (entity instanceof Villager villager) {
            var profession = villager.getVillagerData().profession();
            if (!profession.is(VillagerProfession.NONE) && !profession.is(VillagerProfession.NITWIT)) {
                restocks = Math.clamp(saved(level, villager).getIntOr("RestocksToday", 0), 0, 255);
            }
        }
        return new EntityTimers(growUp, breed, love, conversion, lay, restocks, locked);
    }

    private static CompoundTag saved(ServerLevel level, Entity entity) {
        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        entity.saveWithoutId(out);
        return out.buildResult();
    }
}
