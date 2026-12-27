package unified.server.paper;

import org.bukkit.ServerTickManager;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Villager;
import org.bukkit.entity.ZombieVillager;
import unified.protocol.capability.EntityTimers;
import unified.protocol.server.Extracted;
import unified.protocol.time.TimedSnapshot;

/**
 * {@code unified:entity_timers} on Paper (TI-E1), public API only. Absent on Paper (D6, no NMS): the armadillo scute
 * timer (no API). {@link Ageable#getAgeLock()} is Bukkit's own age lock, which may differ from vanilla's golden
 * dandelion lock; the client also suppresses growing up when its synced vanilla lock flag is set. Main thread only.
 */
final class EntityTimersReader {
    private EntityTimersReader() {
    }

    static boolean eligible(Entity entity) {
        return ages(entity) || entity instanceof ZombieVillager;
    }

    /**
     * Whether vanilla gives this entity an age ({@code AgeableMob}). Bukkit also calls zombies, piglins and zoglins
     * {@link Ageable}: they have no age, and a baby reports −1, which would read as "grows up in one tick" (REV-009).
     */
    private static boolean ages(Entity entity) {
        return entity instanceof Ageable && !(entity instanceof Monster)
                && !(entity instanceof org.bukkit.entity.Player);
    }

    static Extracted read(Entity entity, ServerTickManager ticks) {
        EntityTimers timers = timers(entity, ticks);
        return new Extracted(timers.revision(), timers.encode());
    }

    @SuppressWarnings("deprecation") // 1.21.11 deprecates Ageable.getAgeLock; 26.x does not
    static EntityTimers timers(Entity entity, ServerTickManager ticks) {
        long now = entity.getWorld().getGameTime();
        boolean frozen = ticks.isFrozen() && !ticks.isStepping();
        TimedSnapshot growUp = null;
        TimedSnapshot breed = null;
        TimedSnapshot love = null;
        TimedSnapshot conversion = null;
        TimedSnapshot lay = null;
        int restocks = EntityTimers.NO_RESTOCKS;
        boolean locked = false;
        if (ages(entity) && entity instanceof Ageable ageable) {
            locked = ageable.getAgeLock();
            int age = ageable.getAge();
            if (!ageable.isAdult() && !locked && age < 0) {
                growUp = EntityTimers.at(now, -age, frozen);
            }
            if (entity instanceof Animals animal) {
                if (ageable.isAdult() && age > 0) {
                    breed = EntityTimers.at(now, age, frozen);
                }
                if (animal.getLoveModeTicks() > 0) {
                    love = EntityTimers.at(now, animal.getLoveModeTicks(), frozen);
                }
            }
        }
        if (entity instanceof Chicken chicken && !chicken.isDead() && chicken.isAdult() && !chicken.isChickenJockey()
                && chicken.getEggLayTime() > 0) {
            lay = EntityTimers.at(now, chicken.getEggLayTime(), frozen);
        }
        if (entity instanceof ZombieVillager zombie && zombie.isConverting() && zombie.getConversionTime() > 0) {
            conversion = EntityTimers.at(now, zombie.getConversionTime(), frozen);
        }
        if (entity instanceof Villager villager && villager.getProfession() != Villager.Profession.NONE
                && villager.getProfession() != Villager.Profession.NITWIT) {
            restocks = Math.clamp(villager.getRestocksToday(), 0, 255);
        }
        return new EntityTimers(growUp, breed, love, conversion, lay, restocks, locked);
    }
}
