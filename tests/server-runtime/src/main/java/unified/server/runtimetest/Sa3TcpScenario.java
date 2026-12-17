package unified.server.runtimetest;

import static unified.server.runtimetest.ServerRuntimeGameTest.LOGGER;
import static unified.server.runtimetest.ServerRuntimeGameTest.check;

import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.ItemContainerContents;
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

    private int source;

    private Message.SaState observe() {
        int id = ctx.computeOnClient(mc -> {
            var menu = mc.player.containerMenu;
            int next = ShulkerAccessClient.nextRequestIdForDevelopment();
            check(CompanionClient.shulker(new Message.SaStateRequest(next, menu.containerId, menu.getStateId(), source)),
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
        return move(revision, operation, 0, 0);
    }

    private Message.SaResult move(long revision, ShulkerOp operation, int inner, int other) {
        int id = ctx.computeOnClient(mc -> {
            var intent = ShulkerAccessClient.observe(source, operation, inner, other, ShulkerAmount.ALL);
            int next = ShulkerAccessClient.nextRequestIdForDevelopment();
            check(CompanionClient.shulker(new Message.SaAction(next, revision, mc.player.containerMenu.containerId,
                    intent.stateId(), intent.cursor(), operation, source, inner, other, ShulkerAmount.ALL)), "sent action");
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

    private ItemStack slot(int index) {
        return ctx.computeOnClient(mc -> mc.player.containerMenu.getSlot(index).getItem().copy());
    }

    private ItemStack carried() {
        return ctx.computeOnClient(mc -> mc.player.containerMenu.getCarried().copy());
    }

    private long step(long token, ShulkerOp op, int inner, int other) {
        ctx.waitTicks(3);
        var result = move(token, op, inner, other);
        check(result.status() == ShulkerStatus.OK, "source " + source + " " + op + " " + result.status());
        return result.token();
    }

    private void roundTrip(String parent, int index, String query) {
        source = index;
        ctx.waitTicks(5);
        var original = slot(index);
        var contents = original.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        var inner = net.minecraft.core.NonNullList.withSize(27, ItemStack.EMPTY);
        contents.copyInto(inner);
        check(inner.getFirst().is(Items.DIAMOND_SWORD) && carried().isEmpty(), parent + " fixture");
        var before = test.side.console(query);
        check(before.toString().contains("diamond_sword"), parent + " authoritative fixture");
        long revision = step(observe().token(), ShulkerOp.EXTRACT, 0, 0);
        check(ItemStack.matches(carried(), inner.getFirst()), parent + " extracted components");
        revision = step(revision, ShulkerOp.SWAP, 4, 0);
        check(ItemStack.matches(carried(), inner.get(4)), parent + " swap destination");
        revision = step(revision, ShulkerOp.SWAP, 4, 0);
        check(ItemStack.matches(carried(), inner.getFirst()), parent + " reverse swap");
        revision = step(revision, ShulkerOp.INSERT, 0, 0);
        check(carried().isEmpty() && ItemStack.matches(original, slot(index)), parent + " restored cursor");
        revision = step(revision, ShulkerOp.QUICK_MOVE_OUT, 4, 0);
        int destination = ctx.computeOnClient(mc -> {
            for (var target : mc.player.containerMenu.slots) {
                if (target.container == mc.player.getInventory() && ItemStack.matches(target.getItem(), inner.get(4))) {
                    return target.index;
                }
            }
            return -1;
        });
        check(destination >= 0 && carried().isEmpty(), parent + " quick extraction");
        step(revision, ShulkerOp.QUICK_MOVE_IN, 255, destination);
        check(slot(destination).isEmpty() && carried().isEmpty() && ItemStack.matches(original, slot(index))
                && before.equals(test.side.console(query)), parent + " round-trip full component conservation");
        LOGGER.info("SA3 TCP {} all operations conserved", parent);
        source = 0;
    }

    private void closeParent() {
        ctx.runOnClient(mc -> mc.player.closeContainer());
        ctx.waitTicks(6);
    }

    private void parents(String replace) {
        roundTrip("chest", 0, "data get block 0 100 2 Items");
        closeParent();
        for (String type : List.of("trapped_chest", "barrel", "ender_chest", "double")) {
            if (!type.equals("double")) test.side.command("item replace block 0 100 2 container.0 with minecraft:air");
            if (type.equals("double")) {
                test.side.command("setblock 0 100 2 chest[facing=north,type=left]");
                test.side.command("setblock 1 100 2 chest[facing=north,type=right]");
            } else {
                test.side.command("setblock 0 100 2 " + type);
            }
            boolean ender = type.equals("ender_chest");
            test.side.command(ender ? "item replace entity Sa3Host enderchest.0 with " + Sa1FabricScenario.RICH_BOX : replace);
            ctx.waitTicks(6);
            ctx.getInput().pressKey(options -> options.keyUse);
            ctx.waitFor(mc -> mc.player.containerMenu instanceof ChestMenu chest
                    && chest.slots.stream().anyMatch(s -> s.getItem().is(Items.SHULKER_BOX)), 200);
            int box = ctx.computeOnClient(mc -> mc.player.containerMenu.slots.stream()
                    .filter(s -> s.getItem().is(Items.SHULKER_BOX)).findFirst().orElseThrow().index);
            if (type.equals("double")) check(ctx.computeOnClient(mc ->
                    ((ChestMenu) mc.player.containerMenu).getRowCount()) == 6, "actual double chest");
            roundTrip(type, box, ender ? "data get entity Sa3Host EnderItems" : "data get block 0 100 2 Items");
            closeParent();
            if (ender) test.side.command("setblock 0 100 2 chest");
        }
        for (int index : new int[] {9, 36}) {
            String name = index == 9 ? "inventory.0" : "hotbar.0";
            test.side.command("item replace entity Sa3Host " + name + " with " + Sa1FabricScenario.RICH_BOX);
            ctx.waitTicks(6);
            ctx.getInput().pressKey(options -> options.keyInventory);
            ctx.waitFor(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen, 100);
            roundTrip(name, index, "data get entity Sa3Host Inventory");
            closeParent();
            test.side.command("item replace entity Sa3Host " + name + " with minecraft:air");
        }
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
            parents(replace);
            test.side.console("unified config set providers.shulker_access false");
            ctx.waitFor(mc -> !CompanionClient.shulkerAccess(), 200);
            sync.signal("done");
        } else sync.await("done");
        test.disconnect();
        barrier("left", "");
        LOGGER.info("[server-runtime] SA3 {} race {} over dedicated TCP", me, result.status());
    }
}
