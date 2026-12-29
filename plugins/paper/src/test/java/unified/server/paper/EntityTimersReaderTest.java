package unified.server.paper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.function.Function;
import org.bukkit.ServerTickManager;
import org.bukkit.World;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Dolphin;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Piglin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zoglin;
import org.bukkit.entity.Zombie;
import org.bukkit.entity.ZombieVillager;
import org.junit.jupiter.api.Test;
import unified.protocol.capability.EntityTimers;

/** TI-E1 on Paper, against fake Bukkit objects: the same entities and timers as the Fabric provider (REV-009). */
class EntityTimersReaderTest {
    private static final java.util.Set<String> OLD_DOLPHINS = java.util.Set.of("1.21", "1.21.1");
    private final Fakes fakes = new Fakes();
    private final ServerTickManager ticks = fakes.of(ServerTickManager.class, Map.of());

    /** A baby as CraftBukkit reports it: not adult, with the given age, being cured for 6000 ticks. */
    private <T extends Entity> T baby(Class<T> type, int age) {
        World world = fakes.of(World.class, Map.of("getGameTime", a -> 1_000L));
        Map<String, Function<Object[], Object>> answers = Map.of("getWorld", a -> world, "isAdult", a -> false,
                "getAge", a -> age, "isConverting", a -> true, "getConversionTime", a -> 6_000);
        return fakes.of(type, answers);
    }

    @Test
    void onlyMobsWithAVanillaAgeOrACureAreAnswered() {
        assertTrue(EntityTimersReader.eligible(baby(Cow.class, -24_000)));
        // Dolphins have an age since Minecraft 1.21.2; before it Bukkit does not call them Ageable either.
        assertEquals(!OLD_DOLPHINS.contains(System.getProperty("unified.test.minecraft")),
                EntityTimersReader.eligible(baby(Dolphin.class, -24_000)));
        assertTrue(EntityTimersReader.eligible(baby(ZombieVillager.class, -1)));
        assertFalse(EntityTimersReader.eligible(baby(Zombie.class, -1)));
        assertFalse(EntityTimersReader.eligible(baby(Piglin.class, -1)));
        assertFalse(EntityTimersReader.eligible(baby(Zoglin.class, -1)));
        assertFalse(EntityTimersReader.eligible(baby(Player.class, 0)));
    }

    @Test
    void aBabyZombieVillagerHasACureTimerAndNoGrowth() {
        EntityTimers cured = EntityTimersReader.timers(baby(ZombieVillager.class, -1), ticks);
        assertNull(cured.growUp());
        assertNotNull(cured.conversion());
        assertEquals(6_000, cured.conversion().remainingTicks());
        assertEquals(24_000, EntityTimersReader.timers(baby(Cow.class, -24_000), ticks).growUp().remainingTicks());
    }
}
