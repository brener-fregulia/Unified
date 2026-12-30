package unified.server.runtimetest;

import static unified.server.runtimetest.ServerRuntimeGameTest.LOGGER;
import static unified.server.runtimetest.ServerRuntimeGameTest.check;

import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import unified.client.era.ClientEra;
import unified.test.era.EraData;

/**
 * CA-AC-10 (container-access-v1.md §8): Container Access on a dedicated server without any Unified mod. The player's
 * own statistics on the server count what was opened. Vanilla's spawn protection and a locked chest refuse exactly as
 * they do for a direct click, and nothing is tried again.
 */
final class ContainerAccessScenario {
    private final ClientGameTestContext ctx;
    private final ServerProcess server;
    private String player;

    ContainerAccessScenario(ClientGameTestContext ctx, ServerProcess server) {
        this.ctx = ctx;
        this.server = server;
    }

    void run() {
        player = ctx.computeOnClient(mc -> mc.getUser().getName());
        server.runChecked("setworldspawn 0 100 0");
        server.runChecked("scoreboard objectives add ca_open minecraft.custom:minecraft.open_chest");
        server.runChecked("scoreboard objectives add ca_barrel minecraft.custom:minecraft.open_barrel");
        server.runChecked("gamemode survival @a");
        server.runChecked("setblock 0 101 3 chest[facing=north]");
        server.runChecked("setblock 0 101 2 oak_wall_sign[facing=north]");
        // An operator exists, so spawn protection is active; the player is one and may act.
        server.run("op " + player);
        server.runChecked("tp " + player + " 0.5 100 0.5 0 5");
        ctx.waitTicks(20);

        click();
        check(open(), "operator inside spawn protection: the chest behind the sign opens over TCP");
        close();
        check(score("ca_open") == 1, "opened once on the server, was " + score("ca_open"));

        // Someone else is the only operator: the protection now covers this player.
        server.run("op UnifiedFixtureOp");
        server.run("deop " + player);
        ctx.waitTicks(10);
        click();
        ctx.waitTicks(20);
        check(!open() && score("ca_open") == 1, "spawn protection refuses: nothing opened, statistic "
                + score("ca_open"));
        server.runChecked("setblock 0 101 2 air");
        ctx.waitTicks(5);
        click();
        ctx.waitTicks(20);
        check(!open() && score("ca_open") == 1, "the same refusal for a direct click on the chest");
        server.runChecked("setblock 0 101 2 oak_wall_sign[facing=north]");

        // Outside the protected radius the same player may open it.
        server.runChecked("forceload add 97 -3 103 7");
        ctx.waitTicks(40);
        server.runChecked("fill 97 99 -3 103 99 7 stone");
        server.runChecked("setblock 100 101 3 barrel");
        server.runChecked("tp " + player + " 100.5 100 0.5 0 5");
        ctx.waitTicks(40);
        server.runChecked("summon item_frame 100 101 2 {Facing:2b,Item:{id:\"minecraft:diamond\",count:1}}");
        ctx.waitTicks(20);
        click();
        check(open(), "a barrel behind an item frame, no operator, outside spawn protection");
        close();
        check(score("ca_barrel") == 1, "one opening, was " + score("ca_barrel"));

        // A locked container refuses; one click stays one refusal.
        server.runChecked("data merge block 100 101 3 " + EraData.lock("minecraft:stick"));
        ctx.waitTicks(10);
        click();
        ctx.waitTicks(20);
        check(!open(), "a locked barrel stays closed");
        // Vanilla counts a barrel's use before the lock answers: exactly one more means exactly one attempt.
        check(score("ca_barrel") == 2, "one refused attempt, was " + (score("ca_barrel") - 1));
        List<String> frame = server.runChecked("data get entity @e[type=item_frame,limit=1] ItemRotation");
        check(frame.stream().anyMatch(l -> l.endsWith(": 0b")), "the framed item was never turned: " + frame);
        server.run("deop UnifiedFixtureOp");
        server.run("forceload remove all");
        LOGGER.info("[server-runtime] Container Access over TCP passed");
    }

    private void click() {
        ctx.getInput().pressKey(o -> o.keyUse);
        ctx.waitTicks(15);
    }

    private boolean open() {
        return ctx.computeOnClient(mc -> ClientEra.screen(mc) instanceof AbstractContainerScreen<?>);
    }

    private void close() {
        ctx.runOnClient(mc -> mc.player.closeContainer());
        ctx.waitTicks(5);
    }

    private int score(String objective) {
        for (String line : server.run("scoreboard players get " + player + " " + objective)) {
            if (line.contains(" has ")) {
                return Integer.parseInt(line.substring(line.indexOf(" has ") + 5).split(" ")[0]);
            }
        }
        return 0;
    }
}
