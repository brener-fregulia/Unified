package unified.server.runtimetest;

import static unified.server.runtimetest.ServerRuntimeGameTest.LOGGER;
import static unified.server.runtimetest.ServerRuntimeGameTest.check;

import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import unified.protocol.message.Message;
import unified.protocol.shulker.ShulkerAmount;
import unified.protocol.shulker.ShulkerOp;
import unified.protocol.shulker.ShulkerStatus;
import unified.qol.core.companion.CompanionClient;
import unified.qol.feature.shulkeraccess.ShulkerAccessClient;
import unified.server.runtimetest.sa1.Sa1FabricScenario;

/** Two independent clients, one isolated Fabric process. Only the first client owns the console. */
final class Sa3TcpScenario {
    private final ServerRuntimeGameTest test;
    private final ClientGameTestContext ctx;
    private final boolean host;
    private final LanScenario sync;
    private final String me;
    private final String peer;

    Sa3TcpScenario(ServerRuntimeGameTest test, boolean host) {
        this.test = test;
        this.ctx = test.ctx;
        this.host = host;
        sync = new LanScenario(test, host);
        me = host ? "host" : "guest";
        peer = host ? "guest" : "host";
    }

    private String barrier(String step, String value) {
        sync.signal(me + step, value);
        return sync.read(sync.await(peer + step));
    }

    private Message.SaState observe() {
        int id = ctx.computeOnClient(mc -> {
            var menu = mc.player.containerMenu;
            int next = ShulkerAccessClient.nextRequestIdForDevelopment();
            check(CompanionClient.shulker(new Message.SaStateRequest(next, menu.containerId, menu.getStateId(), 0)),
                    "sent observation request");
            return next;
        });
        ctx.waitFor(mc -> ShulkerAccessClient.lastMessageForDevelopment() instanceof Message.SaState state
                && state.requestId() == id, 200);
        var result = ctx.computeOnClient(mc -> (Message.SaState) ShulkerAccessClient.lastMessageForDevelopment());
        check(result.status() == ShulkerStatus.OK && result.token() != 0
                && ctx.computeOnClient(mc -> mc.player.containerMenu.getStateId()) == result.stateId(),
                "complete synchronization before revision " + result.status());
        return result;
    }

    private Message.SaResult move(long revision, ShulkerOp operation) {
        int id = ctx.computeOnClient(mc -> {
            var intent = ShulkerAccessClient.observe(0, operation, 0, 0, ShulkerAmount.ALL);
            int next = ShulkerAccessClient.nextRequestIdForDevelopment();
            check(CompanionClient.shulker(new Message.SaAction(next, revision, mc.player.containerMenu.containerId,
                    intent.stateId(), intent.cursor(), operation, 0, 0, 0, ShulkerAmount.ALL)), "sent action");
            return next;
        });
        ctx.waitFor(mc -> ShulkerAccessClient.lastMessageForDevelopment() instanceof Message.SaResult result
                && result.requestId() == id, 200);
        return ctx.computeOnClient(mc -> (Message.SaResult) ShulkerAccessClient.lastMessageForDevelopment());
    }

    private void open() {
        ctx.getInput().pressKey(options -> options.keyUse);
        ctx.waitFor(mc -> mc.player.containerMenu instanceof ChestMenu chest
                && chest.getSlot(0).getItem().is(Items.SHULKER_BOX), 200);
        ctx.waitTicks(5);
    }

    void run(int port) {
        if (host) sync.signal("port", Integer.toString(port));
        else port = Integer.parseInt(sync.read(sync.await("port")));
        test.connect(port);
        check(!ctx.computeOnClient(mc -> CompanionClient.shulkerAccess()), "off by default");
        String other = barrier("joined", ctx.computeOnClient(mc -> mc.getUser().getName()));
        check(!other.equals(ctx.computeOnClient(mc -> mc.getUser().getName())), "distinct accounts");
        String replace = "item replace block 0 100 2 container.0 with " + Sa1FabricScenario.RICH_BOX;
        List<String> before = List.of();
        if (host) {
            test.setUp();
            test.side.command("op Sa3Host");
            test.side.command("op Sa3Guest");
            test.side.command("gamemode survival @a");
            test.side.command("tp Sa3Guest 0.5 100 4.5 180 29");
            test.side.command("setblock 0 100 2 chest");
            test.side.command(replace);
            before = test.side.console("data get block 0 100 2 Items");
            check(before.toString().contains("diamond_sword"), "authoritative box before race");
            test.side.console("unified config set providers.shulker_access true");
            sync.signal("ready");
        } else sync.await("ready");
        ctx.waitFor(mc -> CompanionClient.shulkerAccess() && CompanionClient.session().orElseThrow().observations(), 300);
        ctx.waitTicks(10);
        open();
        if (!host) sync.await("host-observed");
        var revision = observe();
        if (host) sync.signal("host-observed");
        barrier("observed", "");
        var result = move(revision.token(), ShulkerOp.EXTRACT);
        boolean won = result.status() == ShulkerStatus.OK;
        String opposite = barrier("race", result.status().name());
        check(won ? opposite.equals("STALE") : result.status() == ShulkerStatus.STALE && opposite.equals("OK"),
                "exactly one extraction " + result.status() + "/" + opposite);
        check(ctx.computeOnClient(mc -> won ? mc.player.containerMenu.getCarried().is(Items.DIAMOND_SWORD)
                : mc.player.containerMenu.getCarried().isEmpty()), "one cursor holds sword");
        ctx.takeScreenshot("sa3-race-" + me);
        barrier("cursor", "");
        if (won) check(move(result.token(), ShulkerOp.INSERT).status() == ShulkerStatus.OK, "return sword");
        barrier("returned", "");
        ctx.waitTicks(8);
        check(ctx.computeOnClient(mc -> mc.player.containerMenu.getCarried().isEmpty()), "cursor empty");
        if (host) {
            check(before.equals(test.side.console("data get block 0 100 2 Items")), "full authoritative component equality");
            check(test.side.console("unified player Sa3Host").toString().contains("Shulker Access: granted"),
                    "administration exposes grant and counters");
            var stale = observe();
            test.side.command(replace);
            ctx.waitTicks(5);
            check(move(stale.token(), ShulkerOp.EXTRACT).status() == ShulkerStatus.STALE, "equal replacement");
            var revoked = observe();
            test.side.command("deop Sa3Host");
            ctx.waitFor(mc -> !CompanionClient.shulkerAccess(), 200);
            test.side.command("op Sa3Host");
            ctx.waitFor(mc -> CompanionClient.shulkerAccess(), 200);
            ctx.waitTicks(5);
            check(move(revoked.token(), ShulkerOp.EXTRACT).status() == ShulkerStatus.STALE, "revocation survives regrant");
            var closed = observe();
            ctx.runOnClient(mc -> mc.player.closeContainer());
            ctx.waitTicks(5);
            open();
            check(move(closed.token(), ShulkerOp.EXTRACT).status() == ShulkerStatus.STALE, "menu generation");
            check(before.equals(test.side.console("data get block 0 100 2 Items")), "refusals conserved all components");
            var automated = observe();
            test.side.command("setblock 0 101 2 hopper");
            test.side.command("item replace block 0 101 2 container.0 with minecraft:gravel");
            ctx.waitFor(mc -> mc.player.containerMenu.getSlot(1).getItem().is(Items.GRAVEL), 200);
            check(move(automated.token(), ShulkerOp.EXTRACT).status() == ShulkerStatus.STALE, "hopper invalidated revision");
            test.side.command("setblock 0 101 2 air");
            test.side.command("item replace block 0 100 2 container.1 with minecraft:air");
            ctx.waitTicks(10);
            var died = observe();
            test.side.command("gamerule immediate_respawn true");
            test.side.command("kill Sa3Host");
            ctx.waitTicks(30);
            test.side.command("tp Sa3Host 0.5 100 0.5 0 29");
            ctx.waitTicks(10);
            open();
            check(move(died.token(), ShulkerOp.EXTRACT).status() == ShulkerStatus.STALE, "death invalidated revision");
            var disconnected = observe();
            test.disconnect();
            test.connect(port);
            ctx.waitFor(mc -> CompanionClient.shulkerAccess(), 300);
            open();
            check(move(disconnected.token(), ShulkerOp.EXTRACT).status() == ShulkerStatus.STALE, "reconnect isolation");
            check(before.equals(test.side.console("data get block 0 100 2 Items")), "authoritative final state");
            test.side.console("unified config set providers.shulker_access false");
            ctx.waitFor(mc -> !CompanionClient.shulkerAccess(), 200);
            sync.signal("done");
        } else sync.await("done");
        test.disconnect();
        barrier("left", "");
        LOGGER.info("[server-runtime] SA3 {} race {} over dedicated TCP", me, result.status());
    }
}
