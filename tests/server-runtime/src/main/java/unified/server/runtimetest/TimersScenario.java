package unified.server.runtimetest;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/**
 * TI-E1 over a real TCP connection, shared by the Fabric and Paper scenarios: a growing calf counts down, an age-locked
 * one says so without a countdown, a farmer reports today's restocks, a zombie is never asked, and the live switch
 * removes the rows. Each step summons a new mob (answers are cached per entity).
 */
final class TimersScenario {
    private static final String AT = " 0.5 100 2.5 ";
    private static final String KILL = "kill @e[tag=at3t]";

    private TimersScenario() {
    }

    static void run(ClientGameTestContext ctx, Consumer<String> command, Supplier<List<String>> lines, String where) {
        check(ctx.computeOnClient(mc -> QolProbe.hasTimersGrant()), where + ": unified:entity_timers granted by default");

        command.accept("summon minecraft:cow" + AT + "{NoAI:1b,Silent:1b,Age:-24000,Tags:[\"at3t\"]}");
        check(waitFor(ctx, lines, l -> l.startsWith("Grows up in ")), where + ": calf countdown, lines " + lines.get());
        ctx.takeScreenshot("at3-" + where + "-calf-timer");
        command.accept(KILL);

        command.accept("summon minecraft:cow" + AT + "{NoAI:1b,Silent:1b,Age:-24000,AgeLocked:1b,Tags:[\"at3t\"]}");
        // Before 26.1 only Paper has an age lock (Bukkit's own, under the same tag); vanilla ignores the tag.
        boolean locks = unified.test.era.TestEra.AGE_LOCK || where.equals("paper");
        String expected = locks ? "Age locked" : "Grows up in ";
        String absent = locks ? "Grows up in " : "Age locked";
        check(waitFor(ctx, lines, l -> l.startsWith(expected)), where + ": age lock, lines " + lines.get());
        ctx.waitTicks(40);
        check(lines.get().stream().noneMatch(l -> l.startsWith(absent)), where + ": age lock, not " + absent);
        command.accept(KILL);

        command.accept("summon minecraft:villager" + AT + "{NoAI:1b,Silent:1b,Tags:[\"at3t\"],VillagerData:"
                + "{profession:\"minecraft:farmer\",level:1,type:\"minecraft:plains\"}}");
        check(waitFor(ctx, lines, l -> l.equals("Restocks today: 0")), where + ": restocks, lines " + lines.get());
        check(lines.get().stream().noneMatch(l -> l.matches(".*[0-9a-f]{8}-[0-9a-f]{4}.*")), where + ": no UUID");
        command.accept(KILL);

        // The test servers are peaceful, where a summoned zombie is removed at once (REV-009: the zombie check below
        // passed without one).
        command.accept("difficulty easy");
        // REV-009: Bukkit calls zombies ageable; a baby being cured has a cure timer and, on both platforms, no growth.
        command.accept("summon minecraft:zombie_villager" + AT
                + "{NoAI:1b,Silent:1b,IsBaby:1b,ConversionTime:6000,Tags:[\"at3t\"]}");
        boolean cure = waitFor(ctx, lines, l -> l.startsWith("Cured in at most "));
        if (!cure) { // the server's log then says what became of it
            command.accept("data get entity @e[tag=at3t,limit=1]");
            command.accept("execute as @e[distance=..200] run data get entity @s Pos");
            ctx.waitTicks(20);
        }
        check(cure, where + ": cure, lines " + lines.get());
        for (int i = 0; i < 60; i++) {
            check(lines.get().stream().noneMatch(l -> l.startsWith("Grows up in ")), where + ": a baby zombie villager "
                    + "never grows up, lines " + lines.get());
            ctx.waitTick();
        }
        command.accept(KILL);

        long start = sent(ctx);
        command.accept("summon minecraft:zombie" + AT + "{NoAI:1b,Silent:1b,Tags:[\"at3t\"]}");
        ctx.waitTicks(60);
        check(ctx.computeOnClient(mc -> mc.crosshairPickEntity instanceof net.minecraft.world.entity.monster.zombie.Zombie),
                where + ": the zombie is there and targeted");
        check(sent(ctx) == start, where + ": a zombie is never asked");
        command.accept(KILL);
        command.accept("difficulty peaceful");

        command.accept("unified config set providers.entity_timers false");
        ctx.waitTicks(10);
        command.accept("summon minecraft:cow" + AT + "{NoAI:1b,Silent:1b,Age:-24000,Tags:[\"at3t\"]}");
        ctx.waitTicks(60);
        check(lines.get().stream().noneMatch(l -> l.startsWith("Grows up in ")),
                where + ": provider off, no countdown, lines " + lines.get());
        command.accept(KILL);
        command.accept("unified config set providers.entity_timers true");
        ctx.waitTicks(5);
    }

    private static long sent(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> QolProbe.queriesSent());
    }

    private static boolean waitFor(ClientGameTestContext ctx, Supplier<List<String>> lines,
            java.util.function.Predicate<String> line) {
        for (int i = 0; i < 100; i++) {
            if (lines.get().stream().anyMatch(line)) {
                return true;
            }
            ctx.waitTicks(2);
        }
        return false;
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
