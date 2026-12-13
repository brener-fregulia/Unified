package unified.server.runtimetest;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/**
 * TI-O1 over a real TCP connection, shared by the Fabric and Paper scenarios: the horse family never syncs its owner,
 * so a tamed horse is asked once through {@code unified:entity_owner}, an untamed one never; an owner nobody can name
 * keeps the TP1 wording; the provider turned off live leaves "Tamed". Each step uses a new horse because answers are
 * cached per animal for the 60 s TTL.
 */
final class OwnerScenario {
    private static final String SUMMON = "summon minecraft:horse 0.5 100 2.5 {NoAI:1b,Silent:1b,Tags:[\"at3o\"]}";
    private static final String KILL = "kill @e[type=minecraft:horse,tag=at3o]";
    private static final UUID UNKNOWN = UUID.fromString("2b6c4c1e-0000-4000-8000-0000000000c3");

    private OwnerScenario() {
    }

    static void run(ClientGameTestContext ctx, Consumer<String> command, Supplier<List<String>> lines, String where) {
        check(ctx.computeOnClient(mc -> QolProbe.hasOwnerGrant()), where + ": unified:entity_owner granted by default");
        String name = ctx.computeOnClient(mc -> mc.player.getName().getString());
        UUID self = ctx.computeOnClient(mc -> mc.player.getUUID());

        long start = sent(ctx);
        command.accept(SUMMON);
        ctx.waitTicks(60);
        // TI-E1: an untamed horse is asked for its timers only (one QUERY), never for an owner.
        check(sent(ctx) - start <= 1, where + ": untamed horse, at most the timers query, was " + (sent(ctx) - start));
        command.accept(KILL);

        start = sent(ctx);
        owned(command, self);
        check(waitFor(ctx, lines, "Owner: " + name), where + ": horse owner named, lines " + lines.get());
        ctx.waitTicks(60);
        long asked = sent(ctx) - start;
        // Owner and timers of the same horse travel in one QUERY (TI-E1 batching).
        check(asked >= 1 && asked <= 2, where + ": a tamed horse is asked once (or one retry), was " + asked);
        ctx.takeScreenshot("at3-" + where + "-horse-owner");
        command.accept(KILL);

        owned(command, UNKNOWN);
        check(waitFor(ctx, lines, "Tamed (owner name unavailable)"), where + ": unknown owner, lines " + lines.get());
        check(lines.get().stream().noneMatch(l -> l.contains("2b6c4c1e")), where + ": UUID never shown");
        command.accept(KILL);

        command.accept("unified config set providers.entity_owner false");
        owned(command, self);
        ctx.waitTicks(40);
        check(waitFor(ctx, lines, "Tamed"), where + ": provider off, lines " + lines.get());
        command.accept(KILL);
        command.accept("unified config set providers.entity_owner true");
        ctx.waitTicks(5);
    }

    private static void owned(Consumer<String> command, UUID owner) {
        command.accept(SUMMON);
        command.accept("data merge entity @e[type=minecraft:horse,tag=at3o,limit=1] {Tame:1b,Owner:" + ints(owner) + "}");
    }

    static String ints(UUID id) {
        long m = id.getMostSignificantBits();
        long l = id.getLeastSignificantBits();
        return "[I;" + (int) (m >> 32) + "," + (int) m + "," + (int) (l >> 32) + "," + (int) l + "]";
    }

    private static long sent(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> QolProbe.queriesSent());
    }

    private static boolean waitFor(ClientGameTestContext ctx, Supplier<List<String>> lines, String line) {
        for (int i = 0; i < 100; i++) {
            if (lines.get().contains(line)) {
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
