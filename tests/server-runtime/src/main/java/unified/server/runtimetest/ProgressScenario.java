package unified.server.runtimetest;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/**
 * TI-B1 over a real TCP connection, shared by the Fabric and Paper scenarios: furnace, brewing stand, beehive and
 * lectern rows from {@code unified:block_progress}; the comparator output only on Fabric (Paper has no API for it, D6);
 * the furnace fuel percentage only where the total burn time is known (Fabric); the provider turned off live leaves
 * the client-synced rows. Each target is looked at from the usual spot, two blocks ahead.
 */
final class ProgressScenario {
    private ProgressScenario() {
    }

    static void run(ClientGameTestContext ctx, Consumer<String> command, Supplier<List<String>> lines, String where,
            boolean paper) {
        check(ctx.computeOnClient(mc -> QolProbe.hasProgressGrant()), where + ": unified:block_progress granted");

        // The scenario before this one ends with a horse still falling over (20 ticks) in the crosshair and the session
        // renegotiating: its last query must not be counted here. The count then starts before the furnace exists.
        command.accept("setblock 0 100 2 air");
        ctx.waitTicks(60);
        long start = sent(ctx);
        command.accept("setblock 0 100 2 furnace");
        ctx.waitTicks(40);
        long unlit = sent(ctx) - start;
        check(unlit == 0, where + ": unlit furnace, no query, sent " + unlit);
        command.accept("item replace block 0 100 2 container.0 with raw_iron 4");
        command.accept("item replace block 0 100 2 container.1 with coal");
        check(waitFor(ctx, lines, l -> l.startsWith("Cooking: ")), where + ": cooking row, lines " + lines.get());
        check(waitFor(ctx, lines, l -> paper ? l.matches("Fuel: \\d+:\\d\\d left") : l.matches("Fuel: \\d+%, .*")),
                where + ": fuel row " + (paper ? "without" : "with") + " a percentage, lines " + lines.get());
        start = sent(ctx);
        ctx.waitTicks(60);
        long asked = sent(ctx) - start;
        check(asked <= 1, where + ": furnace asked at most once in 3 s, was " + asked);
        ctx.takeScreenshot("at3-" + where + "-furnace-progress");
        // TI-E1 stage 1: a full result slot stalls the furnace. Vanilla resets the progress of a lit furnace that
        // cannot smelt, so the cooking row goes away (within the 10 s revalidation) instead of counting down.
        command.accept("item replace block 0 100 2 container.2 with iron_ingot 64");
        check(waitForNone(ctx, lines, l -> l.startsWith("Cooking: ")),
                where + ": stalled furnace shows no cooking countdown, lines " + lines.get());

        command.accept("setblock 0 100 2 air");
        // Comparator: a row on Fabric; on Paper UNAVAILABLE once, then the negative cache keeps it silent.
        command.accept("tp @a 0.5 100 0.5 0 39");
        command.accept("setblock 0 100 2 comparator");
        if (paper) {
            start = sent(ctx);
            ctx.waitTicks(40);
            command.accept("tp @a 0.5 100 0.5 180 0"); // look away and back: a new generation
            ctx.waitTicks(10);
            command.accept("tp @a 0.5 100 0.5 0 39");
            ctx.waitTicks(120);
            long comparator = sent(ctx) - start;
            check(comparator == 1, where + ": comparator asked once despite looking away and back, was " + comparator);
            check(lines.get().stream().noneMatch(l -> l.startsWith("Output")), where + ": no comparator row");
        } else {
            check(waitFor(ctx, lines, l -> l.startsWith("Output: ")), where + ": comparator row, " + lines.get());
        }
        command.accept("tp @a 0.5 100 0.5 0 29");
        command.accept("setblock 0 100 2 air");
        command.accept("setblock 0 100 2 beehive");
        check(waitFor(ctx, lines, l -> l.equals("Bees: 0/3")), where + ": bees row, lines " + lines.get());

        command.accept("setblock 0 100 2 air");
        command.accept("setblock 0 100 2 lectern[has_book=true]{Book:{id:\"minecraft:writable_book\",count:1,"
                + "components:{\"minecraft:writable_book_content\":{pages:[\"x\",\"y\",\"z\"]}}},Page:1}");
        check(waitFor(ctx, lines, l -> l.equals("Page 2 of 3")), where + ": lectern page, lines " + lines.get());

        command.accept("setblock 0 100 2 air");
        command.accept("setblock 0 100 2 brewing_stand");
        command.accept("item replace block 0 100 2 container.4 with blaze_powder");
        check(waitFor(ctx, lines, l -> l.startsWith("Fuel: ")), where + ": brewing fuel row, lines " + lines.get());

        // Live switch: the client-synced lectern row stays, the page row goes.
        command.accept("unified config set providers.block_progress false");
        command.accept("setblock 0 100 2 air");
        command.accept("setblock 0 100 2 lectern[has_book=true]{Book:{id:\"minecraft:writable_book\",count:1,"
                + "components:{\"minecraft:writable_book_content\":{pages:[\"x\",\"y\"]}}}}");
        ctx.waitTicks(40);
        check(lines.get().contains("Has a book") && lines.get().stream().noneMatch(l -> l.startsWith("Page")),
                where + ": provider off, client row only, lines " + lines.get());
        command.accept("unified config set providers.block_progress true");
        command.accept("setblock 0 100 2 air");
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

    /** Up to 15 s: a row disappears once the cached answer is revalidated. */
    private static boolean waitForNone(ClientGameTestContext ctx, Supplier<List<String>> lines,
            java.util.function.Predicate<String> line) {
        for (int i = 0; i < 150; i++) {
            if (lines.get().stream().noneMatch(line)) {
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
