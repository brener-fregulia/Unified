package unified.server.runtimetest;

import static unified.server.runtimetest.ServerRuntimeGameTest.LOGGER;
import static unified.server.runtimetest.ServerRuntimeGameTest.check;

import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.Items;
import unified.client.era.ClientEra;
import unified.protocol.message.Message;
import unified.protocol.shulker.ShulkerAmount;
import unified.protocol.shulker.ShulkerOp;
import unified.protocol.shulker.ShulkerStatus;
import unified.qol.core.companion.CompanionClient;
import unified.qol.feature.shulkeraccess.ShulkerAccessClient;
import unified.server.runtimetest.sa1.Sa1FabricScenario;
import unified.test.era.EraData;
import unified.test.era.TestEra;

/**
 * Two independent clients, one isolated server process: Fabric (SA3) or, with {@code paper}, a qualified Paper 26.3 build with
 * Unified Server Paper and the SA4 test fixture plugin (SA4). Only the first client owns the console.
 */
final class Sa3TcpScenario {
    private final ServerRuntimeGameTest test;
    private final ClientGameTestContext ctx;
    private final boolean host;
    private final LanScenario sync;
    private final String me;
    private final String peer;
    /** SA4: the server is Paper; access comes from the unified.shulker_access permission, not operator status. */
    private final boolean paper;

    Sa3TcpScenario(ServerRuntimeGameTest test, boolean host) {
        this(test, host, false);
    }

    Sa3TcpScenario(ServerRuntimeGameTest test, boolean host, boolean paper) {
        this.paper = paper;
        this.test = test;
        this.ctx = test.ctx;
        this.host = host;
        sync = new LanScenario(test, host);
        me = host ? "host" : "guest";
        peer = host ? "guest" : "host";
    }

    /** Gives a player Shulker Access: Fabric's fallback is operator status; Paper's is the permission alone. */
    private void grant(String player) {
        if (paper) {
            check(test.side.console("sa4 perm " + player + " grant").toString().contains("has=true"), "granted " + player);
        } else {
            test.side.command("op " + player);
        }
    }

    private void revoke(String player) {
        if (paper) {
            check(test.side.console("sa4 perm " + player + " deny").toString().contains("has=false"), "revoked " + player);
        } else {
            test.side.command("deop " + player);
        }
    }

    private String barrier(String step, String value) {
        sync.signal(me + step, value);
        return sync.read(sync.await(peer + step));
    }

    private int source;

    /** SA4.1: BUSY answers the test harness itself retried (raw frames only, never a production gesture). */
    private int harnessRetries;

    /**
     * A raw observation the test sends itself. A BUSY answer (the server's per-tick budget, transient by protocol) is
     * an <em>infrastructure</em> retry, at most four times, logged and counted: an observation changes nothing, so a
     * retry cannot hide a conservation failure. Production gestures never go through this helper.
     */
    private Message.SaState observe() {
        Message.SaState result = observeOnce();
        for (int retry = 0; retry < 4 && result.status() == ShulkerStatus.BUSY; retry++) {
            harnessRetries++;
            LOGGER.info("SA4.1 harness retry: raw observation answered BUSY (server request budget, nothing applied)");
            ctx.waitTicks(4);
            result = observeOnce();
        }
        check(result.status() == ShulkerStatus.OK && result.token() != 0
                && ctx.computeOnClient(mc -> mc.player.containerMenu.getStateId()) == result.stateId(),
                "complete synchronization before revision " + result.status()
                        + (result.status() == ShulkerStatus.OK || !host ? "" : " " + test.side.console("unified stats")));
        return result;
    }

    private Message.SaState observeOnce() {
        int id = ctx.computeOnClient(mc -> {
            var menu = mc.player.containerMenu;
            int next = ShulkerAccessClient.nextRequestIdForDevelopment();
            check(CompanionClient.shulker(new Message.SaStateRequest(next, menu.containerId, menu.getStateId(), source)),
                    "sent observation request");
            return next;
        });
        // By request id: the view's own prefetch may answer in between and replace the last message.
        ctx.waitFor(mc -> ShulkerAccessClient.answerForDevelopment(id) instanceof Message.SaState, 200);
        return ctx.computeOnClient(mc -> (Message.SaState) ShulkerAccessClient.answerForDevelopment(id));
    }

    private Message.SaResult move(long revision, ShulkerOp operation) {
        return move(revision, operation, 0, 0);
    }

    private Message.SaResult move(long revision, ShulkerOp operation, int inner, int other) {
        var seen = ctx.computeOnClient(mc -> ShulkerAccessClient.observe(source, operation, inner, other,
                ShulkerAmount.ALL));
        return moveSeen(revision, operation, inner, other, seen.stateId(), seen.cursor());
    }

    /** A raw action carrying an explicit observed state id and cursor digest (the race resends exactly these). */
    private Message.SaResult moveSeen(long revision, ShulkerOp operation, int inner, int other, int stateId,
            int cursor) {
        int id = ctx.computeOnClient(mc -> {
            int next = ShulkerAccessClient.nextRequestIdForDevelopment();
            check(CompanionClient.shulker(new Message.SaAction(next, revision, mc.player.containerMenu.containerId,
                    stateId, cursor, operation, source, inner, other, ShulkerAmount.ALL)), "sent action");
            return next;
        });
        ctx.waitFor(mc -> ShulkerAccessClient.answerForDevelopment(id) instanceof Message.SaResult, 200);
        return ctx.computeOnClient(mc -> (Message.SaResult) ShulkerAccessClient.answerForDevelopment(id));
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
        LOGGER.info("SA stats before {}: {}", "parents", test.side.console("unified stats"));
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
            ctx.waitFor(mc -> ClientEra.screen(mc) instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen, 100);
            roundTrip(name, index, "data get entity Sa3Host Inventory");
            closeParent();
            test.side.command("item replace entity Sa3Host " + name + " with minecraft:air");
        }
    }

    // ---- SA3.1: Inventory Tabs over dedicated TCP ----

    /** A shown cell's centre (SA3.2: hidden parent slots are out of the screen, cells are drawn at their place). */
    private int[] cellCenter(int cell) {
        return ctx.computeOnClient(mc -> unified.qol.core.gui.ContainerViews.cellCenter(
                (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) ClientEra.screen(mc), cell));
    }

    private int[] slotCenter(int menuSlot) {
        return ctx.computeOnClient(mc -> {
            var screen = (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) ClientEra.screen(mc);
            var acc = (unified.qol.mixin.ContainerScreenLayoutAccessor) screen;
            var slot = screen.getMenu().getSlot(menuSlot);
            return new int[] {acc.qolUnified$layoutLeft() + slot.x + 8, acc.qolUnified$layoutTop() + slot.y + 8};
        });
    }

    private int playerSlotWith(net.minecraft.world.item.Item item) {
        return ctx.computeOnClient(mc -> {
            for (var s : mc.player.containerMenu.slots) {
                if (s.container == mc.player.getInventory() && s.getItem().is(item)) return s.index;
            }
            return -1;
        });
    }

    /** SA3.2: real Shift + left drag across every shown cell; with Shift held the whole time. */
    private void shiftDragAcrossCells() {
        double scale = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        int[] first = cellCenter(0);
        ctx.getInput().setCursorPos(first[0] * scale, first[1] * scale);
        ctx.waitTicks(2);
        ctx.getInput().holdShift();
        ctx.runOnClient(mc -> PaperTabsScenario.button(mc, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,
                true));
        for (int i = 0; i < 27; i++) {
            int[] c = cellCenter((i / 9) % 2 == 0 ? i : (i / 9) * 9 + 8 - i % 9);
            ctx.getInput().setCursorPos(c[0] * scale, c[1] * scale);
            ctx.waitTicks(1);
        }
        ctx.runOnClient(mc -> PaperTabsScenario.button(mc, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,
                false));
        ctx.getInput().releaseShift();
        ctx.waitFor(mc -> !unified.qol.feature.shulkeraccess.ShulkerAccessClient.busy(), 200);
        ctx.waitTicks(10);
    }

    /** The chest holds exactly the shown box at slot 0 and nothing else (the scenario's parent). */
    private static boolean onlyTheBox(List<String> data) {
        String all = String.join("\n", data);
        return all.contains("Slot: 0b") && all.contains("shulker_box") && !all.matches("(?s).*Slot: ([1-9]|1[0-9]|2[0-6])b.*");
    }

    /** No click packet left the client for a hidden parent slot or as a quick move while the box was shown. */
    private void noHiddenClicks(String what) {
        var clicks = ctx.computeOnClient(mc -> unified.qol.core.gui.ContainerViews.sentClicksForDevelopment());
        LOGGER.info("SA3.2 {} click packets while shown: {}", what, clicks);
        for (String line : clicks) {
            String[] parts = line.split(" ");
            check(line.endsWith("BLOCKED") || Integer.parseInt(parts[1]) >= 27 && !parts[0].equals("QUICK_MOVE")
                    && !parts[0].equals("PICKUP_ALL"), what + ": no click packet for the hidden parent: " + line);
        }
    }

    private void clickWithoutWaiting(int[] at) {
        double scale = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos(at[0] * scale, at[1] * scale);
        ctx.waitTicks(2);
        ctx.runOnClient(mc -> PaperTabsScenario.button(mc, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,
                true));
        ctx.runOnClient(mc -> PaperTabsScenario.button(mc, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,
                false));
    }

    private void press(int[] at) {
        clickWithoutWaiting(at);
        ctx.waitTicks(2);
        ctx.waitFor(mc -> !unified.qol.feature.shulkeraccess.ShulkerAccessClient.busy(), 200);
        ctx.waitTicks(6);
    }

    private boolean viewShown() {
        return ctx.computeOnClient(mc -> ClientEra.screen(mc) instanceof net.minecraft.client.gui.screens.inventory
                .AbstractContainerScreen<?> screen && unified.qol.core.gui.ContainerViews.active(screen) != null);
    }

    private void selectBoxTab() {
        ctx.waitFor(mc -> unified.qol.feature.inventorytabs.InventoryTabsHooks.session(ClientEra.screen(mc)) != null
                && unified.qol.feature.inventorytabs.InventoryTabsHooks.session(ClientEra.screen(mc)).shown(), 100);
        int[] tab = ctx.computeOnClient(mc -> {
            var b = unified.qol.feature.inventorytabs.InventoryTabsHooks.session(ClientEra.screen(mc)).visibleButtons()
                    .getFirst();
            return new int[] {b.getX() + b.getWidth() / 2, b.getY() + b.getHeight() / 2};
        });
        press(tab);
        check(viewShown(), "the box tab shows the box in place of the chest grid");
        ctx.waitTicks(10); // the schema 2 observation follows a complete synchronization
    }

    /**
     * Real clicks through the tab view over dedicated TCP, an external source replacement while the tab is shown, and
     * policy revocation while it is shown: read-only, nothing sent, nothing written.
     */
    private void tabs(String replace) {
        LOGGER.info("SA stats before {}: {}", "tabs", test.side.console("unified stats"));
        test.side.command("setblock 1 100 2 air");
        test.side.command("setblock 0 100 2 chest");
        test.side.command(replace);
        open();
        List<String> before = test.side.console("data get block 0 100 2 Items");
        selectBoxTab();
        ctx.runOnClient(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks.resetGesturesForDevelopment());
        press(cellCenter(0));
        check(carried().is(Items.DIAMOND_SWORD), "tab view extraction over TCP: "
                + unified.qol.feature.shulkeraccess.ShulkerAccessClient.lastStatusForDevelopment());
        ctx.takeScreenshot("sa31-tab-view-" + me);
        press(cellCenter(0));
        check(carried().isEmpty() && before.equals(test.side.console("data get block 0 100 2 Items")),
                "tab view insertion restored every component");
        // SA3.2: Shift + click extraction, then Shift + click insertion from the player's inventory; the box stays
        // shown after every synchronization over TCP and the parent is exactly what it was.
        ctx.runOnClient(mc -> unified.qol.core.gui.ContainerViews.resetForDevelopment());
        ctx.getInput().holdShift();
        press(cellCenter(0));
        check(viewShown() && playerSlotWith(Items.DIAMOND_SWORD) >= 0, "Shift + click extraction keeps the box shown: "
                + unified.qol.feature.shulkeraccess.ShulkerAccessClient.lastStatusForDevelopment());
        press(slotCenter(playerSlotWith(Items.DIAMOND_SWORD)));
        ctx.getInput().releaseShift();
        check(viewShown() && playerSlotWith(Items.DIAMOND_SWORD) < 0, "Shift + click insertion keeps the box shown: "
                + unified.qol.feature.shulkeraccess.ShulkerAccessClient.lastStatusForDevelopment());
        ctx.waitTicks(20);
        check(viewShown(), "the box stays shown after the dedicated server's synchronization");
        // SA3.3: Inventory Mouse Tweaks over the box, every step a schema 2 Shulker Access operation over TCP. The
        // box and its tab stay shown on every sampled tick, and the hidden parent is never addressed.
        List<String> parentBefore = test.side.console("data get block 0 100 2 Items");
        var boxBefore = boxContents();
        int flicker = 0;
        flicker += drag(cells(), true, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
        noHiddenClicks("Shift-drag out");
        check(boxContents().stream().allMatch(ItemStack::isEmpty), "Shift-drag moved every stack out over TCP: "
                + boxContents() + " " + unified.qol.feature.shulkeraccess.ShulkerAccessClient.lastStatusForDevelopment()
                + " " + test.side.console("unified player " + name()));
        flicker += drag(playerSlots(), true, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
        noHiddenClicks("Shift-drag in");
        check(playerSlots().isEmpty() && same(boxBefore, boxContents()), "Shift-drag moved every stack back in: "
                + boxContents());
        test.side.command("give Sa3Host minecraft:dirt 8");
        ctx.waitTicks(8);
        press(slotCenter(playerSlotWith(Items.DIRT))); // a vanilla pickup: the next observation follows it
        ctx.waitTicks(10);
        List<int[]> right = List.of(cellCenter(20), cellCenter(21), cellCenter(22), cellCenter(23));
        flicker += drag(right, false, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT);
        check(carried().is(Items.DIRT) && carried().getCount() == 4 && boxContents().subList(20, 24).stream()
                .allMatch(i -> i.is(Items.DIRT) && i.getCount() == 1), "right-drag placed one dirt per cell over TCP: "
                + carried() + " " + boxContents().subList(20, 24) + " "
                + unified.qol.feature.shulkeraccess.ShulkerAccessClient.lastStatusForDevelopment() + " "
                + test.side.console("unified player " + name()));
        flicker += drag(right, false, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
        check(carried().is(Items.DIRT) && carried().getCount() == 8 && same(boxBefore, boxContents()),
                "left-drag collected the dirt back over TCP: " + carried());
        long[] counters = ctx.computeOnClient(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks
                .gestureCountersForDevelopment());
        LOGGER.info("SA3.3 TCP Mouse Tweaks: sent {} skipped {} stopped {}; frames without the box or its tab: {}",
                counters[0], counters[1], counters[2], flicker);
        check(flicker == 0, "no tick without the selected box and its tab during the gestures (" + flicker + ")");
        ctx.takeScreenshot("sa33-mouse-tweaks-" + me);
        press(slotCenter(emptyPlayerSlot()));
        test.side.command("clear Sa3Host minecraft:dirt");
        ctx.waitTicks(6);
        List<String> parentAfter = test.side.console("data get block 0 100 2 Items");
        LOGGER.info("SA3.3 parent before gestures: {} after: {}", parentBefore, parentAfter);
        check(onlyTheBox(parentBefore) && onlyTheBox(parentAfter),
                "Mouse Tweaks over the box never put anything into or took anything from the hidden parent");
        // A visible external change (an identical replacement sends nothing; "equal replacement" above covers it).
        test.side.command("item replace block 0 100 2 container.0 with minecraft:shulker_box");
        ctx.waitTicks(6);
        check(!viewShown(), "an external replacement returned the view to the parent");
        test.side.command(replace);
        ctx.waitTicks(6);
        before = test.side.console("data get block 0 100 2 Items");
        selectBoxTab();
        // SA3.3: the provider disabled while a box is shown: back to the parent, no tabs, nothing sent or written.
        long sent = unified.qol.feature.shulkeraccess.ShulkerAccessClient.sentActionsForDevelopment();
        test.side.console("unified config set providers.shulker_access false");
        ctx.waitFor(mc -> !CompanionClient.shulkerAccess(), 200);
        ctx.waitTicks(4);
        check(!viewShown() && !tabsShown() && parentSlotsActive(), "revocation: back to the parent's own slots, no tab");
        check(sent == unified.qol.feature.shulkeraccess.ShulkerAccessClient.sentActionsForDevelopment()
                && before.equals(test.side.console("data get block 0 100 2 Items")), "revocation: nothing sent or written");
        ctx.takeScreenshot("sa33-revoked-" + me);
        closeParent();
        open();
        ctx.waitTicks(10);
        check(!tabsShown(), "provider disabled: no tab on a newly opened parent");
        test.side.console("unified config set providers.shulker_access true");
        ctx.waitFor(mc -> CompanionClient.shulkerAccess(), 200);
        awaitTabs("provider enabled again");
        revoke("Sa3Host");
        ctx.waitFor(mc -> !CompanionClient.shulkerAccess(), 200);
        ctx.waitTicks(4);
        check(!tabsShown(), "unauthorized player: no tab");
        grant("Sa3Host");
        ctx.waitFor(mc -> CompanionClient.shulkerAccess(), 200);
        awaitTabs("player authorized again");
        check(before.equals(test.side.console("data get block 0 100 2 Items")), "availability changes wrote nothing");
        LOGGER.info("SA3.3 TCP availability: provider off, revocation while shown and unauthorized verified");
        firstObservationBusy(replace);
    }

    /**
     * The first observation of a parent meets an exhausted request budget: the server read nothing, so the tabs come
     * once the budget refills. The box arrives in an open chest while other requests keep the budget empty.
     */
    private void firstObservationBusy(String replace) {
        closeParent();
        test.side.command("item replace block 0 100 2 container.0 with minecraft:air");
        ctx.waitTicks(6);
        ctx.getInput().pressKey(options -> options.keyUse);
        ctx.waitFor(mc -> mc.player.containerMenu instanceof ChestMenu, 200);
        ctx.waitTicks(5);
        boolean busy = false;
        for (int tick = 0; tick < 60 && !busy; tick++) {
            if (tick == 10) test.side.command(replace);
            ctx.runOnClient(mc -> {
                var menu = mc.player.containerMenu;
                for (int i = 0; i < 10; i++) {
                    CompanionClient.shulker(new Message.SaStateRequest(ShulkerAccessClient.nextRequestIdForDevelopment(),
                            menu.containerId, menu.getStateId(), 0));
                }
            });
            ctx.waitTicks(1);
            busy = tick > 10 && ctx.computeOnClient(mc -> ShulkerAccessClient.lastStatusForDevelopment()
                    == ShulkerStatus.BUSY && ShulkerAccessClient.parentState() == ShulkerAccessClient.Parent.UNKNOWN);
        }
        check(busy, "first observation: the exhausted budget answered it BUSY");
        awaitTabs("first observation answered BUSY");
        LOGGER.info("SA3.3 TCP availability: a BUSY first observation recovers");
    }

    // ---- SA3.4: interaction parity and peers over dedicated TCP ----

    /** The wheel over a point: {@code amount} whole steps (negative: down), then until the gesture ends. */
    private void wheel(int[] at, int amount) {
        double scale = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos(at[0] * scale, at[1] * scale);
        ctx.waitTicks(2);
        ctx.getInput().scroll(amount);
        ctx.waitTicks(2);
        ctx.waitFor(mc -> !ShulkerAccessClient.busy()
                && !unified.qol.feature.shulkeraccess.ShulkerAccessHooks.gestureRunningForDevelopment(), 400);
        ctx.waitTicks(8);
    }

    private int playerCount(net.minecraft.world.item.Item item) {
        return ctx.computeOnClient(mc -> mc.player.getInventory().countItem(item));
    }

    private int boxCount(net.minecraft.world.item.Item item) {
        return boxContents().stream().filter(i -> i.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    /** Reconnects as {@code peer} (null: this build), with the parent open again. */
    private void reconnect(String peer, int port) {
        test.disconnect();
        ctx.runOnClient(mc -> CompanionClient.peerForDevelopment(peer));
        test.connect(port);
        ctx.waitTicks(40);
        open();
        ctx.waitTicks(10);
    }

    /**
     * SA3.4 (inventory-tabs-v1.md SA3.4): single-item wheel transfers over schema 2 and the negotiated extension, every
     * step a fresh observation's revision; then an SA3.3 peer (no extension: tabs and every older operation still work,
     * the wheel is refused and a raw single transfer is INVALID OP) and a schema-1 peer (no access on a dedicated
     * server: no tab, Shulker Preview stays). The parent and the player's items are checked after every part.
     */
    private void parity(String replace, int port) {
        LOGGER.info("SA stats before {}: {}", "parity", test.side.console("unified stats"));
        source = 0;
        check(ctx.computeOnClient(mc -> CompanionClient.shulkerSingleTransfers()), "dedicated: single transfers granted");
        List<String> parent = test.side.console("data get block 0 100 2 Items");
        if (!viewShown()) selectBoxTab();
        var box = boxContents();
        test.side.command("give Sa3Host minecraft:gravel 8");
        ctx.waitTicks(8);
        ctx.runOnClient(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks.resetGesturesForDevelopment());
        wheel(slotCenter(playerSlotWith(Items.GRAVEL)), -3);
        check(playerCount(Items.GRAVEL) == 5 && boxCount(Items.GRAVEL) == 3, "wheel over TCP: three steps pushed three "
                + "gravel into the box: " + playerCount(Items.GRAVEL) + "/" + boxCount(Items.GRAVEL) + " "
                + ShulkerAccessClient.lastStatusForDevelopment());
        wheel(slotCenter(playerSlotWith(Items.GRAVEL)), 2);
        check(playerCount(Items.GRAVEL) == 7 && boxCount(Items.GRAVEL) == 1, "wheel over TCP: two steps up pulled two");
        int gravelCell = -1;
        for (int i = 0; i < 27; i++) if (boxContents().get(i).is(Items.GRAVEL)) gravelCell = i;
        wheel(cellCenter(gravelCell), -4);
        check(playerCount(Items.GRAVEL) == 8 && boxCount(Items.GRAVEL) == 0 && same(box, boxContents()),
                "wheel over TCP: the last one pushed out, the rest of the wheel moved nothing more");
        long[] counters = ctx.computeOnClient(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks
                .gestureCountersForDevelopment());
        LOGGER.info("SA3.4 TCP wheel: sent {} skipped {} stopped {} observations {}", counters[0], counters[1],
                counters[2], counters[3]);
        check(parent.equals(test.side.console("data get block 0 100 2 Items")), "wheel over TCP: the parent and the box "
                + "exactly as before");
        noHiddenClicks("wheel");
        ctx.takeScreenshot("sa34-wheel-" + me);
        // A raw single transfer naming a non-player slot is malformed; one naming the box's own slot is refused.
        var hiddenRevision = observe();
        int bad = ctx.computeOnClient(mc -> {
            var menu = mc.player.containerMenu;
            var intent = ShulkerAccessClient.observe(source, ShulkerOp.QUICK_MOVE_IN, 255, 0, ShulkerAmount.ONE);
            int next = ShulkerAccessClient.nextRequestIdForDevelopment();
            check(CompanionClient.shulker(new Message.SaAction(next, hiddenRevision.token(), menu.containerId, intent.stateId(),
                    intent.cursor(), ShulkerOp.QUICK_MOVE_IN, source, 255, 5, ShulkerAmount.ONE)), "sent");
            return next;
        });
        ctx.waitFor(mc -> ShulkerAccessClient.answerForDevelopment(bad) != null, 200);
        var refused = ctx.computeOnClient(mc -> (Message.SaResult) ShulkerAccessClient.answerForDevelopment(bad));
        check(refused.status() == ShulkerStatus.INVALID, "a single transfer from a hidden parent slot is refused: "
                + refused.status());
        check(parent.equals(test.side.console("data get block 0 100 2 Items")), "and nothing was written");
        test.side.command("clear Sa3Host minecraft:gravel");

        // An SA3.4 peer (SA3.5): single transfers, but no swaps and no even split. The keys and the split over a cell
        // are refused with the notice and nothing is sent; a raw swap it never declared is INVALID OP.
        reconnect("sa3.4", port);
        check(ctx.computeOnClient(mc -> CompanionClient.shulkerSingleTransfers() && !CompanionClient.shulkerPlayerSwaps()
                && !CompanionClient.shulkerSpreads()), "SA3.4 peer: single transfers without swaps or the even split");
        selectBoxTab();
        check(tabsShown(), "SA3.4 peer: tabs available");
        long before34 = ShulkerAccessClient.sentActionsForDevelopment();
        ctx.runOnClient(mc -> unified.qol.core.gui.ContainerViews.resetForDevelopment());
        double scale34 = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        int[] cell0 = cellCenter(0);
        ctx.getInput().setCursorPos(cell0[0] * scale34, cell0[1] * scale34);
        ctx.waitTicks(2);
        ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_9);
        ctx.waitTicks(6);
        check(before34 == ShulkerAccessClient.sentActionsForDevelopment() && ctx.computeOnClient(mc ->
                unified.qol.core.gui.ContainerViews.noticeForDevelopment()) == unified.qol.core.gui.ContainerViews.Notice.BLOCKED
                && parent.equals(test.side.console("data get block 0 100 2 Items")),
                "SA3.4 peer: a number key over a cell is refused with the notice, nothing sent");
        var revision34 = observe();
        ctx.waitTicks(3); // Separate the raw frame from the full synchronization tick.
        check(move(revision34.token(), ShulkerOp.SWAP_PLAYER, 0, 8).detail() == unified.protocol.shulker.ShulkerDetail.OP
                && parent.equals(test.side.console("data get block 0 100 2 Items")),
                "SA3.4 peer: an undeclared swap is INVALID OP, nothing written");

        // An SA3.3 peer: no single-transfer extension.
        reconnect("sa3.3", port);
        check(ctx.computeOnClient(mc -> CompanionClient.shulkerAccess() && !CompanionClient.shulkerSingleTransfers()),
                "SA3.3 peer: Shulker Access without single transfers");
        selectBoxTab();
        check(tabsShown(), "SA3.3 peer: tabs available without the optional gesture");
        press(cellCenter(0));
        check(carried().is(Items.DIAMOND_SWORD), "SA3.3 peer: an older operation (extraction) still works");
        press(cellCenter(0));
        check(carried().isEmpty() && parent.equals(test.side.console("data get block 0 100 2 Items")),
                "SA3.3 peer: and insertion");
        long sent = ShulkerAccessClient.sentActionsForDevelopment();
        ctx.runOnClient(mc -> unified.qol.core.gui.ContainerViews.resetForDevelopment());
        wheel(cellCenter(0), -1);
        check(sent == ShulkerAccessClient.sentActionsForDevelopment() && ctx.computeOnClient(mc ->
                unified.qol.core.gui.ContainerViews.noticeForDevelopment()) == unified.qol.core.gui.ContainerViews.Notice.BLOCKED,
                "SA3.3 peer: the wheel is refused with the notice, nothing sent");
        // A peer that sends the frame anyway, without having declared the extension: INVALID OP, token consumed.
        var revision = observe();
        int raw = ctx.computeOnClient(mc -> {
            var menu = mc.player.containerMenu;
            int playerSlot = -1;
            for (var sl : menu.slots) {
                if (sl.container == mc.player.getInventory() && sl.getContainerSlot() >= 9 && !sl.hasItem()) {
                    playerSlot = sl.index;
                    break;
                }
            }
            var intent = ShulkerAccessClient.observe(source, ShulkerOp.QUICK_MOVE_OUT, 1, playerSlot, ShulkerAmount.ONE);
            int next = ShulkerAccessClient.nextRequestIdForDevelopment();
            check(CompanionClient.shulker(new Message.SaAction(next, revision.token(), menu.containerId, intent.stateId(),
                    intent.cursor(), ShulkerOp.QUICK_MOVE_OUT, source, 1, playerSlot, ShulkerAmount.ONE)), "sent");
            return next;
        });
        ctx.waitFor(mc -> ShulkerAccessClient.answerForDevelopment(raw) != null, 200);
        var undeclared = ctx.computeOnClient(mc -> (Message.SaResult) ShulkerAccessClient.answerForDevelopment(raw));
        check(undeclared.status() == ShulkerStatus.INVALID && undeclared.detail() == unified.protocol.shulker.ShulkerDetail.OP,
                "undeclared single transfer: INVALID OP, " + undeclared.status() + " " + undeclared.detail());
        check(move(revision.token(), ShulkerOp.EXTRACT).status() == ShulkerStatus.STALE, "and its token was consumed");
        check(parent.equals(test.side.console("data get block 0 100 2 Items")), "SA3.3 peer: nothing written");
        ctx.takeScreenshot("sa34-older-peer-" + me);

        // A schema-1 peer on a dedicated server: Shulker Access needs schema 2 there, so no access and no tab.
        reconnect("schema1", port);
        check(ctx.computeOnClient(mc -> CompanionClient.session().isPresent() && !CompanionClient.shulkerAccess()),
                "schema-1 peer: connected, no Shulker Access");
        check(!tabsShown(), "schema-1 peer: no tab");
        String peerReport = test.side.console("unified player Sa3Host").toString();
        check(peerReport.contains("Shulker Access now: unavailable, not negotiated")
                && peerReport.contains("Permission now: yes"),
                "SA4.1: a client without the capability is reported as such, not as unauthorized: " + peerReport);
        check(ctx.computeOnClient(mc -> unified.qol.QolUnifiedClient.core().lifecycle().state("shulker_preview")
                == unified.qol.core.FeatureState.ACTIVE), "schema-1 peer: Shulker Preview stays available");
        check(!ctx.computeOnClient(mc -> CompanionClient.shulker(new Message.SaStateRequest(
                ShulkerAccessClient.nextRequestIdForDevelopment(), mc.player.containerMenu.containerId,
                mc.player.containerMenu.getStateId(), source))), "schema-1 peer: no Shulker Access frame can be sent");
        // Vanilla's own clicks on the parent are unchanged.
        press(slotCenter(0));
        check(carried().is(Items.SHULKER_BOX), "schema-1 peer: a vanilla click takes the box");
        press(slotCenter(0));
        check(carried().isEmpty() && parent.equals(test.side.console("data get block 0 100 2 Items")),
                "schema-1 peer: and puts it back");
        ctx.takeScreenshot("sa34-schema1-peer-" + me);
        reconnect(null, port);
        check(ctx.computeOnClient(mc -> CompanionClient.shulkerSingleTransfers()), "this build again: single transfers");
        LOGGER.info("SA3.4 TCP: wheel, raw refusals, SA3.3 peer and schema-1 peer verified");
    }

    /** A real drag through {@code path} (first point pressed); returns the ticks without the box and its tab. */
    private int drag(List<int[]> path, boolean shift, int button) {
        double scale = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        int missing = 0;
        ctx.getInput().setCursorPos(path.getFirst()[0] * scale, path.getFirst()[1] * scale);
        ctx.waitTicks(2);
        if (shift) ctx.getInput().holdShift();
        ctx.runOnClient(mc -> PaperTabsScenario.button(mc, button, true));
        for (int[] p : path) {
            ctx.getInput().setCursorPos(p[0] * scale, p[1] * scale);
            ctx.waitTicks(1);
            if (!viewShown() || !tabsShown()) missing++;
        }
        ctx.runOnClient(mc -> PaperTabsScenario.button(mc, button, false));
        if (shift) ctx.getInput().releaseShift();
        for (int i = 0; i < 400 && ctx.computeOnClient(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessClient
                .busy() || unified.qol.feature.shulkeraccess.ShulkerAccessHooks.gestureRunningForDevelopment()); i++) {
            ctx.waitTicks(1);
            if (!viewShown() || !tabsShown()) missing++;
        }
        ctx.waitTicks(8);
        return missing;
    }

    private List<int[]> cells() {
        List<int[]> out = new java.util.ArrayList<>();
        for (int i = 0; i < 27; i++) out.add(cellCenter((i / 9) % 2 == 0 ? i : (i / 9) * 9 + 8 - i % 9));
        return out;
    }

    /** The player's storage slots that hold something, as screen points. */
    private List<int[]> playerSlots() {
        List<Integer> slots = ctx.computeOnClient(mc -> mc.player.containerMenu.slots.stream()
                .filter(s -> s.container == mc.player.getInventory() && s.getContainerSlot() < 36 && s.hasItem())
                .map(s -> s.index).toList());
        return slots.stream().map(this::slotCenter).toList();
    }

    private int emptyPlayerSlot() {
        return ctx.computeOnClient(mc -> mc.player.containerMenu.slots.stream()
                .filter(s -> s.container == mc.player.getInventory() && s.getContainerSlot() >= 9
                        && s.getContainerSlot() < 36 && !s.hasItem()).findFirst().orElseThrow().index);
    }

    /** The shown box's 27 cells as the client synchronized them. */
    private List<ItemStack> boxContents() {
        return ctx.computeOnClient(mc -> {
            var box = mc.player.containerMenu.getSlot(0).getItem();
            var list = net.minecraft.core.NonNullList.withSize(27, ItemStack.EMPTY);
            box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(list);
            return List.copyOf(list.stream().map(ItemStack::copy).toList());
        });
    }

    /** The same stacks (item, count, every component), in any cells. */
    private static boolean same(List<ItemStack> a, List<ItemStack> b) {
        List<ItemStack> left = new java.util.ArrayList<>(a.stream().filter(i -> !i.isEmpty()).toList());
        for (ItemStack i : b) {
            if (i.isEmpty()) continue;
            var match = left.stream().filter(x -> ItemStack.matches(x, i)).findFirst();
            if (match.isEmpty()) return false;
            left.remove(match.get());
        }
        return left.isEmpty();
    }

    private boolean tabsShown() {
        return ctx.computeOnClient(Sa3TcpScenario::tabsShownOn);
    }

    /** Waits for the tabs; a timeout says what the server answered about the parent. */
    private void awaitTabs(String what) {
        try {
            ctx.waitFor(Sa3TcpScenario::tabsShownOn, 100);
        } catch (AssertionError timeout) {
            throw new AssertionError(what + ": no tab within 100 ticks; " + ctx.computeOnClient(mc -> "parent "
                    + ShulkerAccessClient.parentState() + ", last " + ShulkerAccessClient.lastForDevelopment() + " "
                    + ShulkerAccessClient.lastStatusForDevelopment() + ", message "
                    + ShulkerAccessClient.lastMessageForDevelopment()), timeout);
        }
    }

    private static boolean tabsShownOn(net.minecraft.client.Minecraft mc) {
        var session = unified.qol.feature.inventorytabs.InventoryTabsHooks.session(ClientEra.screen(mc));
        return session != null && session.shown();
    }

    private boolean parentSlotsActive() {
        return ctx.computeOnClient(mc -> {
            var menu = mc.player.containerMenu;
            for (int i = 0; i < 27; i++) if (!menu.getSlot(i).isActive() || menu.getSlot(i).x < 0) return false;
            return true;
        });
    }

    // ---- SA3.5: transactional interaction completion over dedicated TCP, two real clients ----

    private String name() {
        return host ? "Sa3Host" : "Sa3Guest";
    }

    private static final int CHEST = 0;

    /** A raw SA_SPREAD under {@code token} over {@code mask} and {@code players}; returns the answer. */
    private Message.SaResult spreadRaw(long token, int mask, List<Integer> players) {
        int id = ctx.computeOnClient(mc -> {
            var intent = ShulkerAccessClient.observe(source, ShulkerOp.EXTRACT, 0, 0, ShulkerAmount.ALL);
            int next = ShulkerAccessClient.nextRequestIdForDevelopment();
            check(CompanionClient.shulker(new Message.SaSpread(next, token, mc.player.containerMenu.containerId,
                    intent.stateId(), intent.cursor(), source, mask, players)), "sent spread");
            return next;
        });
        ctx.waitFor(mc -> ShulkerAccessClient.answerForDevelopment(id) != null, 200);
        return ctx.computeOnClient(mc -> (Message.SaResult) ShulkerAccessClient.answerForDevelopment(id));
    }

    /** A raw action, answered (looked up by id, whatever else arrives meanwhile). */
    /**
     * A raw cleanup action; a BUSY answer (refused before it was read: nothing applied, the token unused) is an
     * infrastructure retry with the same token after a short wait, at most four times, logged and counted. Any other
     * answer is returned as is.
     */
    private Message.SaResult actRetrying(long token, ShulkerOp op, int inner, int other) {
        var answer = act(token, op, inner, other);
        for (int retry = 0; retry < 4 && answer.status() == ShulkerStatus.BUSY; retry++) {
            harnessRetries++;
            LOGGER.info("SA4.1 harness retry: raw {} answered BUSY (nothing applied)", op);
            ctx.waitTicks(4);
            answer = act(token, op, inner, other);
        }
        return answer;
    }

    /**
     * The regression's setup split, under the forced 50 µs budget: a BUSY answer (nothing applied, the token unused)
     * is retried with the same token after a short wait, at most four times, logged and counted, as in
     * {@link #actRetrying}. Added after {@code run-d45tdssy} failed "[fixture] regression split: BUSY".
     */
    private Message.SaResult spreadRetrying(long token, int mask) {
        var answer = spreadRaw(token, mask, List.of());
        for (int retry = 0; retry < 4 && answer.status() == ShulkerStatus.BUSY; retry++) {
            harnessRetries++;
            LOGGER.info("SA4.1 harness retry: regression split answered BUSY (nothing applied)");
            ctx.waitTicks(4);
            answer = spreadRaw(token, mask, List.of());
        }
        return answer;
    }

    /** Items whose authoritative totals the SA3.5 races and the SA4.1 regression compare. */
    private static final List<String> TRACKED = List.of("brick", "flint", "gravel", "diamond_sword");

    /** Adds every item stack in an SNBT value to {@code out}: an object with an {@code id}, its {@code count} or 1. */
    private static void countItems(Object value, java.util.Map<String, Integer> out) {
        if (value instanceof java.util.Map<?, ?> map) {
            if (map.get("id") instanceof String id && id.startsWith("minecraft:")
                    && out.containsKey(id.substring("minecraft:".length()))) {
                Object count = map.get("count");
                out.merge(id.substring("minecraft:".length()), count == null ? 1 : Integer.parseInt(
                        String.valueOf(count).replaceAll("[bsL]$", "")), Integer::sum);
            }
            map.values().forEach(v -> countItems(v, out));
        } else if (value instanceof List<?> list) {
            list.forEach(v -> countItems(v, out));
        }
    }

    /** A minimal reader for the SNBT text of {@code data get}: objects, lists, quoted strings and bare tokens. */
    private static final class Snbt {
        private final String text;
        private int at;

        Snbt(String text, int at) {
            this.text = text;
            this.at = at;
        }

        Object value() {
            skip();
            char c = text.charAt(at);
            if (c == '{') {
                java.util.Map<String, Object> map = new java.util.LinkedHashMap<>();
                at++;
                while (true) {
                    skip();
                    if (text.charAt(at) == '}') { at++; return map; }
                    String key = String.valueOf(token());
                    skip();
                    at++; // ':'
                    map.put(key, value());
                    skip();
                    if (text.charAt(at) == ',') at++;
                }
            }
            if (c == '[') {
                List<Object> list = new java.util.ArrayList<>();
                at++;
                skip();
                if (text.startsWith("I;", at) || text.startsWith("B;", at) || text.startsWith("L;", at)) at += 2;
                while (true) {
                    skip();
                    if (text.charAt(at) == ']') { at++; return list; }
                    list.add(value());
                    skip();
                    if (text.charAt(at) == ',') at++;
                }
            }
            return token();
        }

        private Object token() {
            skip();
            char c = text.charAt(at);
            if (c == '"' || c == '\'') {
                StringBuilder b = new StringBuilder();
                at++;
                while (text.charAt(at) != c) {
                    if (text.charAt(at) == '\\') at++;
                    b.append(text.charAt(at++));
                }
                at++;
                return b.toString();
            }
            int start = at;
            while (at < text.length() && ",:}] ".indexOf(text.charAt(at)) < 0) at++;
            return text.substring(start, at);
        }

        private void skip() {
            while (at < text.length() && Character.isWhitespace(text.charAt(at))) at++;
        }
    }
    private static final java.util.regex.Pattern FOUND = java.util.regex.Pattern.compile("Found (\\d+)");

    /**
     * SA4.1: the server's authoritative totals of {@link #TRACKED}, never a client's view: the chest at 0 100 2 (the
     * box's cells included, from its block entity) plus each player's inventory, crafting grid and cursor, counted by
     * vanilla's {@code clear <player> <item> 0}, which removes nothing. Host only (it runs server commands).
     */
    private java.util.Map<String, Integer> authoritative() {
        java.util.Map<String, Integer> out = new java.util.TreeMap<>();
        for (String id : TRACKED) out.put(id, 0);
        String chest = String.join(" ", test.side.console("data get block 0 100 2 Items"));
        int data = chest.indexOf('[');
        check(data >= 0, "[fixture] chest data reply: " + chest);
        countItems(new Snbt(chest, data).value(), out);
        for (String player : List.of("Sa3Host", "Sa3Guest")) {
            for (String id : TRACKED) {
                String reply = String.join(" ", test.side.console("clear " + player + " minecraft:" + id + " 0"));
                var found = FOUND.matcher(reply);
                // Vanilla answers "No items were found" (a failure) when the count is zero.
                if (found.find()) out.merge(id, Integer.parseInt(found.group(1)), Integer::sum);
                else check(reply.contains("No items were found"), "[fixture] count reply for " + player + " " + id
                        + ": " + reply);
            }
        }
        return out;
    }

    /** SA4.1 regression: forced-BUSY attempts whose decoys and frame fell into different server ticks. */
    private int forcedMisses;

    /**
     * SA4.1 regression only: sends eight decoy observations for a wrong container (each answered STALE, nothing
     * issued) and then the action, in one client call, so the server meets them in one tick. With
     * {@code limits.shulker_access_tick_micros} at its minimum the decoys spend that tick's Shulker Access budget and
     * the action is refused BUSY before it is read: real admission, never a client-side fake. The answer is returned
     * as is; the caller checks it really was BUSY (a decoy may land in the previous tick).
     */
    private Message.SaResult actAfterDecoys(long token, ShulkerOp op, int inner, int other) {
        int id = ctx.computeOnClient(mc -> {
            var menu = mc.player.containerMenu;
            for (int i = 0; i < 8; i++) {
                CompanionClient.shulker(new Message.SaStateRequest(ShulkerAccessClient.nextRequestIdForDevelopment(),
                        menu.containerId + 1, menu.getStateId(), source));
            }
            var intent = ShulkerAccessClient.observe(source, op, inner, other, ShulkerAmount.ALL);
            int next = ShulkerAccessClient.nextRequestIdForDevelopment();
            check(CompanionClient.shulker(new Message.SaAction(next, token, menu.containerId, intent.stateId(),
                    intent.cursor(), op, source, inner, other, ShulkerAmount.ALL)), "sent action");
            return next;
        });
        ctx.waitFor(mc -> ShulkerAccessClient.answerForDevelopment(id) != null, 200);
        return ctx.computeOnClient(mc -> (Message.SaResult) ShulkerAccessClient.answerForDevelopment(id));
    }

    /**
     * SA4.1 final qualification, deterministic regression of the two initial SA4.1 failures ("concurrent spreads
     * conserved every item"), on the host alone, over real TCP. The pre-{@code 0bccb35} cleanup was
     * {@code t = act(t, 20).token(); act(t, 21);} with neither answer checked. It had two ways to go wrong:
     * <ol>
     * <li><b>First frame BUSY</b>: a BUSY carries token 0, and the client refuses to build a frame with token 0
     * ({@code BAD_VALUE: shulker action}), so the test would have crashed with that exception, not with the observed
     * conservation assertion. Checked here without sending anything: this variant is excluded.</li>
     * <li><b>Second frame BUSY</b>: cell 20 moved out, cell 21 kept its 5 bricks. Replayed here with the second frame
     * forced BUSY by real admission (decoys spend the minimum Shulker Access budget in the same tick). The box
     * differs from the original, the client totals {@code mine()} still match because they count the box (the
     * original combined message showed all 10 bricks), and the server holds every item: the observed signature.</li>
     * </ol>
     * Then the corrected cleanup ({@code actRetrying}) with the same token (BUSY left it unused) restores the box.
     * A forced BUSY that misses (a decoy fell into another tick) is a fixture miss, counted and redone from a fresh
     * split; three misses fail as a fixture problem, never as a product result.
     */
    private void cleanupBusyRegression(List<ItemStack> original) {
        var authoritativeBefore = authoritative();
        var totalsBefore = mine();
        check(same(original, boxContents()), "[fixture] regression starts from the original box");
        // Variant 1 is excluded by construction: the chained token of a BUSY answer (0) cannot even be sent.
        String refused;
        try {
            new Message.SaAction(1, 0, 1, 0, 0, ShulkerOp.QUICK_MOVE_OUT, CHEST, 21, 0, ShulkerAmount.ALL);
            refused = null;
        } catch (unified.protocol.ProtocolException e) {
            refused = e.getMessage();
        }
        LOGGER.info("SA4.1 regression, first-frame BUSY variant: chaining its token 0 throws {}", refused);
        check(refused != null && refused.contains("shulker action"), "a frame with token 0 is refused before sending, "
                + "so a first-frame BUSY could not produce the observed assertion: " + refused);
        // Before any revision is taken: a live configuration change drops every revision (by design).
        test.side.console("unified config set limits.shulker_access_tick_micros 50");
        try {
            for (int attempt = 1; ; attempt++) {
                check(attempt <= 3, "[fixture] the decoys never forced BUSY in 3 attempts (" + forcedMisses
                        + " misses): a fixture problem, not a product result");
                press(slotCenter(playerSlotWith(Items.BRICK)));
                ctx.waitTicks(5);
                var split = spreadRetrying(observe().token(), 0b11 << 20);
                check(split.status() == ShulkerStatus.OK, "[fixture] regression split: " + split.status());
                ctx.waitTicks(10);
                check(boxContents().get(20).getCount() == 5 && boxContents().get(21).getCount() == 5,
                        "[fixture] regression split: 5 bricks in each cell");

                // The pre-0bccb35 cleanup: the first frame answered OK, the second forced BUSY, neither checked.
                var first = actRetrying(split.token(), ShulkerOp.QUICK_MOVE_OUT, 20, 0);
                check(first.status() == ShulkerStatus.OK, "[fixture] first cleanup frame: " + first.status());
                var second = actAfterDecoys(first.token(), ShulkerOp.QUICK_MOVE_OUT, 21, 0);
                ctx.waitTicks(10);
                if (second.status() != ShulkerStatus.BUSY) {
                    forcedMisses++;
                    LOGGER.info("SA4.1 regression: forced BUSY missed ({}); retrying from a fresh split",
                            second.status());
                    check(second.status() == ShulkerStatus.OK && same(original, boxContents())
                            && authoritative().equals(authoritativeBefore),
                            "[fixture] a missed forced BUSY applied normally and restored the box: " + second.status());
                    continue;
                }
                boolean boxAsBefore = same(original, boxContents());
                var totals = mine();
                var server = authoritative();
                LOGGER.info("SA4.1 regression, unchecked cleanup (second frame BUSY): box as before {}; client totals "
                        + "equal {} ({}); authoritative {} (before {}); cells 20/21 {} {}", boxAsBefore,
                        totals.equals(totalsBefore), totals, server, authoritativeBefore, boxContents().get(20),
                        boxContents().get(21));
                check(second.token() == 0, "a BUSY answer carries no token (" + second.token() + ")");
                check(!boxAsBefore && boxContents().get(20).isEmpty() && boxContents().get(21).getCount() == 5,
                        "the unchecked cleanup leaves 5 bricks in cell 21: the observed box discrepancy");
                check(totals.equals(totalsBefore), "the client totals still match (they count the box): the original "
                        + "combined message showed all 10 bricks");
                check(server.equals(authoritativeBefore), "[product] the server holds every item: before "
                        + authoritativeBefore + " after " + server);

                // The corrected cleanup: the same token (the BUSY left it unused), its answer checked.
                int retriesBefore = harnessRetries;
                var corrected = actRetrying(first.token(), ShulkerOp.QUICK_MOVE_OUT, 21, 0);
                ctx.waitTicks(10);
                LOGGER.info("SA4.1 regression, corrected cleanup: {} after {} harness retries", corrected.status(),
                        harnessRetries - retriesBefore);
                check(corrected.status() == ShulkerStatus.OK, "[fixture] the corrected cleanup applied with the token "
                        + "BUSY left unused: " + corrected.status());
                check(same(original, boxContents()), "the corrected cleanup restored the box exactly: " + boxContents());
                check(mine().equals(totalsBefore), "[product] corrected cleanup: client totals as before");
                check(authoritative().equals(authoritativeBefore), "[product] corrected cleanup: server contents as before");
                LOGGER.info("SA4.1 cleanup regression PASS after {} attempt(s), {} forced-BUSY miss(es)", attempt,
                        forcedMisses);
                break;
            }
        } finally {
            test.side.console("unified config set limits.shulker_access_tick_micros "
                    + unified.protocol.server.CompanionConfig.DEFAULT_SHULKER_ACCESS_MICROS);
            ctx.waitTicks(5);
            if (!carried().isEmpty()) press(slotCenter(emptyPlayerSlots(1).getFirst()));
        }
    }

    private Message.SaResult act(long token, ShulkerOp op, int inner, int other) {
        int id = ctx.computeOnClient(mc -> {
            var intent = ShulkerAccessClient.observe(source, op, inner, other, ShulkerAmount.ALL);
            int next = ShulkerAccessClient.nextRequestIdForDevelopment();
            check(CompanionClient.shulker(new Message.SaAction(next, token, mc.player.containerMenu.containerId,
                    intent.stateId(), intent.cursor(), op, source, inner, other, ShulkerAmount.ALL)), "sent action");
            return next;
        });
        ctx.waitFor(mc -> ShulkerAccessClient.answerForDevelopment(id) != null, 200);
        return ctx.computeOnClient(mc -> (Message.SaResult) ShulkerAccessClient.answerForDevelopment(id));
    }

    private void key(int glfw) {
        ctx.getInput().pressKey(glfw);
        ctx.waitTicks(2);
        ctx.waitFor(mc -> !ShulkerAccessClient.busy(), 200);
        ctx.waitTicks(8);
    }

    private void offhandKey() {
        ctx.getInput().pressKey(o -> o.keySwapOffhand);
        ctx.waitTicks(2);
        ctx.waitFor(mc -> !ShulkerAccessClient.busy(), 200);
        ctx.waitTicks(8);
    }

    private void hover(int[] at) {
        double scale = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos(at[0] * scale, at[1] * scale);
        ctx.waitTicks(2);
    }

    private int emptyHotbar() {
        return ctx.computeOnClient(mc -> {
            for (int i = 0; i < 9; i++) if (mc.player.getInventory().getItem(i).isEmpty()) return i;
            return -1;
        });
    }

    private List<Integer> emptyPlayerSlots(int n) {
        return ctx.computeOnClient(mc -> mc.player.containerMenu.slots.stream()
                .filter(s -> s.container == mc.player.getInventory() && s.getContainerSlot() >= 9
                        && s.getContainerSlot() < 36 && !s.hasItem()).limit(n).map(s -> s.index).toList());
    }

    /** Every item this player holds (inventory, offhand, cursor) and the shown box holds, by item and components. */
    private java.util.Map<String, Integer> mine() {
        return ctx.computeOnClient(mc -> {
            java.util.Map<String, Integer> out = new java.util.TreeMap<>();
            var inv = mc.player.getInventory();
            List<ItemStack> all = new java.util.ArrayList<>();
            for (int i = 0; i < inv.getContainerSize(); i++) all.add(inv.getItem(i));
            all.add(mc.player.containerMenu.getCarried());
            var box = mc.player.containerMenu.getSlot(CHEST).getItem();
            var inner = net.minecraft.core.NonNullList.withSize(27, ItemStack.EMPTY);
            box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(inner);
            all.addAll(inner);
            for (ItemStack i : all) {
                if (i.isEmpty() || i.is(Items.SHULKER_BOX)) continue;
                out.merge(i.getItem() + " " + i.getComponentsPatch(), i.getCount(), Integer::sum);
            }
            return out;
        });
    }

    /**
     * SA3.5 (inventory-tabs-v1.md SA3.5): swaps, the atomic even split and the refused drop through real input on a
     * dedicated server; then two players at once: concurrent swaps and spreads on one box (exactly one wins, the other
     * is STALE, nothing moves twice), another player changing the box during a multi-step gesture, a delayed answer
     * that becomes an unknown outcome, authorization lost mid-gesture, the request budget in a real session and the
     * menu closing in flight. After every part: the box, the hidden parent and both players' items are conserved.
     */
    private void transactional(String replace) {
        source = CHEST;
        barrier("sa35-start", "");
        if (host) {
            test.side.command(replace);
            test.side.command("clear Sa3Host");
            test.side.command("clear Sa3Guest");
            test.side.command("give Sa3Host minecraft:brick 10");
            test.side.command("give Sa3Host minecraft:gravel 8");
            test.side.command("give Sa3Guest minecraft:flint 9");
        }
        barrier("sa35-given", "");
        if (ctx.computeOnClient(mc -> mc.player.containerMenu != mc.player.inventoryMenu)) closeParent();
        open();
        selectBoxTab();
        check(ctx.computeOnClient(mc -> CompanionClient.shulkerPlayerSwaps() && CompanionClient.shulkerSpreads()),
                me + ": dedicated Fabric negotiated swaps and the even split");
        var original = boxContents();
        barrier("sa35-open", "");

        if (host) {
            List<String> parent = test.side.console("data get block 0 100 2 Items");
            var items = mine();
            ctx.runOnClient(mc -> unified.qol.core.gui.ContainerViews.resetForDevelopment());
            // Number key: cell 4 (64 cobblestone) with an empty hotbar slot, and back.
            int hotbar = emptyHotbar();
            check(hotbar >= 0, "an empty hotbar slot");
            hover(cellCenter(4));
            key(com.mojang.blaze3d.platform.InputConstants.KEY_1 + hotbar);
            check(boxContents().get(4).isEmpty() && ctx.computeOnClient(mc -> mc.player.getInventory().getItem(hotbar)
                    .is(Items.COBBLESTONE) && mc.player.getInventory().getItem(hotbar).getCount() == 64),
                    "TCP number key: the cell's stack in the hotbar " + ShulkerAccessClient.lastStatusForDevelopment());
            key(com.mojang.blaze3d.platform.InputConstants.KEY_1 + hotbar);
            check(same(original, boxContents()), "TCP number key: and back");
            // Offhand key: cell 3 (60 sticks with a component) and back; the client sees its offhand change.
            ItemStack sticks = original.get(3);
            hover(cellCenter(3));
            offhandKey();
            check(ItemStack.matches(sticks, ctx.computeOnClient(mc -> mc.player.getOffhandItem().copy()))
                    && boxContents().get(3).isEmpty(), "TCP offhand key: the component-bearing stack in the offhand, "
                            + "seen by the client");
            String offhand = String.join(" ", test.side.console("data get entity Sa3Host "
                    + EraData.offhandPath()));
            check(offhand.contains("stick") && offhand.contains("99"), "TCP offhand key: authoritative: " + offhand);
            offhandKey();
            check(same(original, boxContents()) && ctx.computeOnClient(mc -> mc.player.getOffhandItem().isEmpty()),
                    "TCP offhand key: and back");
            check(parent.equals(test.side.console("data get block 0 100 2 Items")) && items.equals(mine()),
                    "TCP swaps: the parent exactly as before, every item conserved");
            // The atomic even split, cells and player slots in one real drag: 10 bricks over four, 2 each, 2 left.
            List<Integer> spare = emptyPlayerSlots(2);
            press(slotCenter(playerSlotWith(Items.BRICK)));
            long sent = ShulkerAccessClient.sentActionsForDevelopment();
            int missing = drag(List.of(cellCenter(20), slotCenter(spare.get(0)), cellCenter(21), slotCenter(spare.get(1))),
                    false, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
            var after = boxContents();
            check(after.get(20).is(Items.BRICK) && after.get(20).getCount() == 2 && after.get(21).getCount() == 2
                    && slot(spare.get(0)).getCount() == 2 && slot(spare.get(1)).getCount() == 2
                    && carried().getCount() == 2 && ShulkerAccessClient.sentActionsForDevelopment() == sent + 1
                    && missing == 0, "TCP even split: two in each destination, two on the cursor, one request: "
                            + after.get(20) + " " + after.get(21) + " " + carried());
            check(items.equals(mine()), "TCP even split: every item conserved");
            ctx.takeScreenshot("sa35-spread-" + me);
            press(slotCenter(spare.get(0)));
            ctx.getInput().holdShift();
            press(cellCenter(20));
            press(cellCenter(21));
            ctx.getInput().releaseShift();
            // Consolidate the two player destinations for the next ten-brick cursor.
            press(slotCenter(spare.get(1)));
            press(slotCenter(spare.get(0)));
            check(slot(spare.get(0)).getCount() == 10 && same(original, boxContents()) && carried().isEmpty() && items.equals(mine()),
                    "TCP even split: the bricks back out of the box");
            // The drop key over a cell stays refused: nothing moves, no item entity.
            ctx.runOnClient(mc -> unified.qol.core.gui.ContainerViews.resetForDevelopment());
            hover(cellCenter(4));
            ctx.getInput().pressKey(o -> o.keyDrop);
            ctx.waitTicks(10);
            check(same(original, boxContents()) && items.equals(mine()) && ctx.computeOnClient(mc ->
                    unified.qol.core.gui.ContainerViews.noticeForDevelopment())
                    == unified.qol.core.gui.ContainerViews.Notice.BLOCKED, "TCP drop key: refused with the notice");
            check(test.side.console("execute if entity @e[type=item,distance=..20,x=0,y=100,z=0]").toString()
                    .contains("failed") || !test.side.console("execute if entity @e[type=item,distance=..20,x=0,y=100,"
                    + "z=0]").toString().contains("passed"), "TCP drop key: no item entity in the world");
            check(parent.equals(test.side.console("data get block 0 100 2 Items")), "TCP SA3.5 input: the parent and the "
                    + "box exactly as before");
            noHiddenClicks("SA3.5 input");
        }
        barrier("sa35-input", "");
        // Isolate raw revision races from automatic tab observations and their full resynchronizations.
        closeParent();
        open();

        // Concurrent swaps on one cell: both players hold a revision, then both swap cell 0 (the sword) with their
        // empty hotbar slot 8. Order the submissions after both observations: exactly one OK, the other STALE.
        ctx.waitTicks(host ? 2 : 5);
        var together = mine();
        long revision = observe().token();
        barrier("sa35-swap-ready", "");
        if (!host) sync.await("sa35-swap-committed");
        ctx.waitTicks(4);
        var swap = act(revision, ShulkerOp.SWAP_PLAYER, 0, 8);
        if (host) sync.signal("sa35-swap-committed");
        String other = barrier("sa35-swap", swap.status().name());
        boolean won = swap.status() == ShulkerStatus.OK;
        check(won ? other.equals("STALE") : swap.status() == ShulkerStatus.STALE && other.equals("OK"),
                "concurrent swaps: exactly one " + swap.status() + "/" + other);
        ctx.waitTicks(10);
        check(ctx.computeOnClient(mc -> mc.player.getInventory().getItem(8).is(Items.DIAMOND_SWORD)) == won,
                "concurrent swaps: the sword in the winner's hotbar only");
        if (won) {
            check(actRetrying(swap.token(), ShulkerOp.SWAP_PLAYER, 0, 8).status() == ShulkerStatus.OK, "the winner swaps back");
        }
        barrier("sa35-swap-back", "");
        ctx.waitTicks(10);
        check(same(original, boxContents()) && together.equals(mine()), "concurrent swaps conserved every item");

        // Concurrent even splits over the same two cells: host 10 bricks, guest 9 flint; exactly one applies.
        // SA4.1 final qualification: product conservation is judged on the server's authoritative contents (the
        // chest with the box's cells, both players' inventories and cursors), apart from the fixture's own cleanup.
        barrier("sa41-auth-baseline", "");
        var authoritativeBefore = host ? authoritative() : null;
        barrier("sa41-auth-baseline-taken", "");
        press(slotCenter(playerSlotWith(host ? Items.BRICK : Items.FLINT)));
        ctx.waitTicks(host ? 2 : 5);
        long spreadToken = observe().token();
        barrier("sa35-spread-ready", "");
        if (!host) sync.await("sa35-spread-committed");
        ctx.waitTicks(4);
        var spread = spreadRaw(spreadToken, 0b11 << 20, List.of());
        if (host) sync.signal("sa35-spread-committed");
        String otherSpread = barrier("sa35-spread", spread.status().name());
        boolean spreadWon = spread.status() == ShulkerStatus.OK;
        check(spreadWon ? otherSpread.equals("STALE") : spread.status() == ShulkerStatus.STALE
                && otherSpread.equals("OK"), "concurrent spreads: exactly one " + spread.status() + "/" + otherSpread);
        ctx.waitTicks(10);
        if (spreadWon) {
            int each = host ? 5 : 4;
            check(boxContents().get(20).getCount() == each && boxContents().get(21).getCount() == each
                    && carried().getCount() == (host ? 0 : 1), "[product] the winner's split: " + each + " in each cell");
        }
        // [product] Right after the race, before any cleanup: the server holds exactly the items it held before.
        barrier("sa41-auth-race", "");
        if (host) {
            var afterRace = authoritative();
            LOGGER.info("SA4.1 authoritative after the concurrent spreads (before cleanup): {} (before {})", afterRace,
                    authoritativeBefore);
            check(afterRace.equals(authoritativeBefore), "[product] concurrent spreads conserved every item on the "
                    + "server: before " + authoritativeBefore + " after " + afterRace);
        }
        barrier("sa41-auth-race-checked", "");
        if (spreadWon) {
            // [fixture] Restores the box for the next part: not a product transaction under test.
            var first = actRetrying(spread.token(), ShulkerOp.QUICK_MOVE_OUT, 20, 0);
            var second = first.status() == ShulkerStatus.OK
                    ? actRetrying(first.token(), ShulkerOp.QUICK_MOVE_OUT, 21, 0) : first;
            LOGGER.info("SA3.5 spread cleanup answers: {} {}", first, second);
            check(first.status() == ShulkerStatus.OK && second.status() == ShulkerStatus.OK,
                    "[fixture] the winner moved its split back out: " + first.status() + " " + second.status());
        }
        barrier("sa35-spread-back", "");
        ctx.waitTicks(10);
        if (!carried().isEmpty()) press(slotCenter(emptyPlayerSlots(1).getFirst()));
        check(same(original, boxContents()), "[fixture] concurrent spreads: the box is as before: " + boxContents());
        check(together.equals(mine()), "[product] concurrent spreads conserved every item: before " + together
                + " after " + mine());
        barrier("sa41-auth-restored", "");
        if (host) {
            var restored = authoritative();
            check(restored.equals(authoritativeBefore), "[product] after the cleanup the server still holds every "
                    + "item: before " + authoritativeBefore + " after " + restored);
            cleanupBusyRegression(original);
        }
        barrier("sa41-cleanup-regression", "");

        // Another player changes the box during a multi-step gesture: the host's answers are delayed while the guest
        // takes the sword out. The host's remaining steps are rebuilt only from a fresh observation and still move
        // gravel only (Q-SA34-1), or the gesture stops and says why; nothing is replayed, lost or duplicated.
        if (host) {
            selectBoxTab();
            ctx.runOnClient(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks.resetGesturesForDevelopment());
            ctx.runOnClient(mc -> ShulkerAccessClient.holdAnswersForDevelopment(true));
            hover(slotCenter(playerSlotWith(Items.GRAVEL)));
            ctx.getInput().scroll(-4);
            ctx.waitTicks(10);
        }
        barrier("sa35-held", "");
        if (!host) {
            long t = observe().token();
            check(act(t, ShulkerOp.EXTRACT, 0, 0).status() == ShulkerStatus.OK, "the guest took the sword mid-gesture");
        }
        barrier("sa35-changed", "");
        if (host) {
            ctx.runOnClient(mc -> ShulkerAccessClient.releaseAnswersForDevelopment());
            ctx.waitFor(mc -> !ShulkerAccessClient.busy() && !unified.qol.feature.shulkeraccess.ShulkerAccessHooks
                    .gestureRunningForDevelopment(), 400);
            ctx.waitTicks(10);
            long[] counters = ctx.computeOnClient(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks
                    .gestureCountersForDevelopment());
            int gravel = playerCount(Items.GRAVEL);
            int inBox = boxCount(Items.GRAVEL);
            LOGGER.info("SA3.5 TCP gesture during another player's change: sent {} skipped {} stopped {} observations {};"
                    + " gravel {} + {}", counters[0], counters[1], counters[2], counters[3], gravel, inBox);
            check(gravel + inBox == 8 && inBox >= 1 && inBox <= 4 && !boxContents().get(0).is(Items.DIAMOND_SWORD),
                    "another player's change mid-gesture: gravel conserved, at most the four steps, the sword gone");
            for (int left = 8; boxCount(Items.GRAVEL) > 0; left--) {
                check(left > 0, "gravel cleanup did not converge");
                int cell = -1;
                for (int i = 0; i < 27; i++) if (boxContents().get(i).is(Items.GRAVEL)) cell = i;
                wheel(cellCenter(cell), -8);
            }
        }
        barrier("sa35-gravel-back", "");
        if (!host) {
            long t = observe().token();
            check(act(t, ShulkerOp.INSERT, 0, 0).status() == ShulkerStatus.OK, "the guest put the sword back");
        }
        barrier("sa35-sword-back", "");
        ctx.waitTicks(10);
        check(same(original, boxContents()) && together.equals(mine()), "mid-gesture change: every item conserved");

        if (host) {
            List<String> parent = test.side.console("data get block 0 100 2 Items");
            var items = mine();
            // A delayed answer past 5 s: an unknown outcome, said once, never retried; the late answer is ignored and
            // the server's own synchronization shows what happened.
            // The client's own token first (a raw observation's answer is not one), so the click is an action at once.
            ctx.runOnClient(mc -> ShulkerAccessClient.prefetch(source));
            ctx.waitFor(mc -> ShulkerAccessClient.hasTokenForDevelopment(source), 200);
            ctx.runOnClient(mc -> ShulkerAccessClient.holdAnswersForDevelopment(true));
            long beforeTimeout = ctx.computeOnClient(mc -> ShulkerAccessClient.sentActionsForDevelopment());
            clickWithoutWaiting(cellCenter(4));
            // A subsequent prefetch can itself time out and replace the last outcome.
            ctx.waitFor(mc -> ShulkerAccessClient.lastForDevelopment() == ShulkerAccessClient.Last.UNKNOWN, 200);
            ctx.runOnClient(mc -> ShulkerAccessClient.releaseAnswersForDevelopment());
            ctx.waitTicks(10);
            check(ctx.computeOnClient(mc -> ShulkerAccessClient.sentActionsForDevelopment()) == beforeTimeout + 1
                    && carried().is(Items.COBBLESTONE) && boxContents().get(4).isEmpty() && items.equals(mine()),
                    "unknown outcome: the server applied it once; the client shows it from vanilla's sync");
            press(cellCenter(4));
            check(carried().isEmpty() && same(original, boxContents()), "put back");
            check(parent.equals(test.side.console("data get block 0 100 2 Items")), "unknown outcome: conserved");
            // Authorization lost mid-gesture: the first step is in flight, the rest is never sent.
            ctx.runOnClient(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks.resetGesturesForDevelopment());
            ctx.runOnClient(mc -> ShulkerAccessClient.holdAnswersForDevelopment(true));
            hover(slotCenter(playerSlotWith(Items.GRAVEL)));
            ctx.getInput().scroll(-4);
            ctx.waitTicks(6);
            revoke("Sa3Host");
            ctx.waitFor(mc -> !CompanionClient.shulkerAccess(), 200);
            ctx.runOnClient(mc -> ShulkerAccessClient.releaseAnswersForDevelopment());
            ctx.waitTicks(20);
            check(boxCount(Items.GRAVEL) <= 1 && playerCount(Items.GRAVEL) + boxCount(Items.GRAVEL) == 8
                    && !ctx.computeOnClient(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks
                            .gestureRunningForDevelopment()), "authorization lost: at most the step in flight applied");
            grant("Sa3Host");
            ctx.waitFor(mc -> CompanionClient.shulkerAccess(), 200);
            closeParent();
            open();
            selectBoxTab();
            for (int left = 8; boxCount(Items.GRAVEL) > 0; left--) {
                check(left > 0, "gravel cleanup did not converge");
                int cell = -1;
                for (int i = 0; i < 27; i++) if (boxContents().get(i).is(Items.GRAVEL)) cell = i;
                wheel(cellCenter(cell), -8);
            }
            check(parent.equals(test.side.console("data get block 0 100 2 Items")) && items.equals(mine()),
                    "authorization lost: conserved");
            // The request budget in a real session: a burst over the bucket gets BUSY, nothing is applied, and the
            // session recovers once the bucket refills.
            int first = ctx.computeOnClient(mc -> {
                var menu = mc.player.containerMenu;
                int start = ShulkerAccessClient.nextRequestIdForDevelopment();
                for (int i = 0; i < 80; i++) {
                    CompanionClient.shulker(new Message.SaStateRequest(ShulkerAccessClient.nextRequestIdForDevelopment(),
                            menu.containerId, menu.getStateId(), source));
                }
                return start;
            });
            ctx.waitTicks(40);
            int busy = ctx.computeOnClient(mc -> {
                int n = 0;
                for (int id = first; id <= first + 81; id++) {
                    if (ShulkerAccessClient.answerForDevelopment(id) instanceof Message.SaState st
                            && st.status() == ShulkerStatus.BUSY) n++;
                }
                return n;
            });
            check(busy > 0, "budget exhaustion in a real session: BUSY answers " + busy);
            ctx.waitTicks(80);
            check(observe().status() == ShulkerStatus.OK, "the session recovers when the bucket refills");
            check(parent.equals(test.side.console("data get block 0 100 2 Items")), "budget: nothing written");
            // The menu closes while a step is in flight: nothing more is sent, nothing is lost.
            ctx.runOnClient(mc -> ShulkerAccessClient.holdAnswersForDevelopment(true));
            hover(slotCenter(playerSlotWith(Items.GRAVEL)));
            ctx.getInput().scroll(-3);
            ctx.waitTicks(6);
            closeParent();
            ctx.runOnClient(mc -> ShulkerAccessClient.releaseAnswersForDevelopment());
            ctx.waitTicks(20);
            open();
            selectBoxTab();
            check(boxCount(Items.GRAVEL) <= 1 && playerCount(Items.GRAVEL) + boxCount(Items.GRAVEL) == 8,
                    "closed in flight: at most the step in flight applied");
            for (int left = 8; boxCount(Items.GRAVEL) > 0; left--) {
                check(left > 0, "gravel cleanup did not converge");
                int cell = -1;
                for (int i = 0; i < 27; i++) if (boxContents().get(i).is(Items.GRAVEL)) cell = i;
                wheel(cellCenter(cell), -8);
            }
            check(parent.equals(test.side.console("data get block 0 100 2 Items")) && items.equals(mine()),
                    "closed in flight: conserved");
            noHiddenClicks("SA3.5 two-client");
            ctx.takeScreenshot("sa35-tcp-" + me);
        }
        barrier("sa35-end", "");
        check(same(original, boxContents()), me + ": the box as at the start of SA3.5");
        LOGGER.info("SA3.5 TCP {}: swaps, even split, drop refusal, concurrency, delay, unknown, authorization, budget "
                + "and closure verified", me);
    }

    void run(int port) {
        if (host) sync.signal("port", Integer.toString(port));
        else port = Integer.parseInt(sync.read(sync.await("port")));
        ctx.runOnClient(mc -> {
            try {
                unified.settings.api.ExperimentalFeatures.setEnabled(true);
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
        test.connect(port);
        check(!ctx.computeOnClient(mc -> CompanionClient.shulkerAccess()), "off by default");
        String other = barrier("joined", ctx.computeOnClient(mc -> mc.getUser().getName()));
        check(!other.equals(ctx.computeOnClient(mc -> mc.getUser().getName())), "distinct accounts");
        String replace = "item replace block 0 100 2 container.0 with " + Sa1FabricScenario.RICH_BOX;
        List<String> before = List.of();
        if (host) {
            test.setUp();
            grant("Sa3Host");
            grant("Sa3Guest");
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
        var seen = ctx.computeOnClient(mc -> ShulkerAccessClient.observe(source, ShulkerOp.EXTRACT, 0, 0,
                ShulkerAmount.ALL));
        var result = moveSeen(revision.token(), ShulkerOp.EXTRACT, 0, 0, seen.stateId(), seen.cursor());
        String opposite = barrier("race", result.status().name());
        // SA4.1 (§6): BUSY is never accepted as the race's losing answer. A side answered BUSY (refused before it was
        // read: nothing applied, token unused) resends the same token, observed state id and cursor once the other
        // side's request is settled; that resend must be refused STALE, which is the stale-observation proof.
        for (int round = 2; round <= 3 && (result.status() == ShulkerStatus.BUSY || opposite.equals("BUSY")); round++) {
            if (result.status() == ShulkerStatus.BUSY) {
                harnessRetries++;
                LOGGER.info("SA4.1 harness retry: race request answered BUSY (nothing applied); resending the same "
                        + "token and observed state, round {}", round);
                result = moveSeen(revision.token(), ShulkerOp.EXTRACT, 0, 0, seen.stateId(), seen.cursor());
            }
            opposite = barrier("race" + round, result.status().name());
        }
        boolean won = result.status() == ShulkerStatus.OK;
        check(won ? opposite.equals("STALE") : result.status() == ShulkerStatus.STALE && opposite.equals("OK"),
                "exactly one extraction, the other refused STALE: " + result.status() + "/" + opposite);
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
            String player = test.side.console("unified player Sa3Host").toString();
            check(player.contains("Shulker Access now: available") && player.contains("Negotiated at connection: granted")
                    && player.contains("Permission now: yes") && player.contains("Session: OK "),
                    "administration exposes the effective access, the grant and counters: " + player);
            var stale = observe();
            test.side.command(replace);
            ctx.waitTicks(5);
            check(move(stale.token(), ShulkerOp.EXTRACT).status() == ShulkerStatus.STALE, "equal replacement");
            var revoked = observe();
            revoke("Sa3Host");
            ctx.waitFor(mc -> !CompanionClient.shulkerAccess(), 200);
            grant("Sa3Host");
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
            test.side.command(TestEra.gameRule("immediate_respawn", true));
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
            tabs(replace);
            parity(replace, port);
            sync.signal("sa35");
        } else sync.await("sa35");
        transactional(replace);
        if (host) sync.signal("done");
        else sync.await("done");
        test.disconnect();
        barrier("left", "");
        if (host) LOGGER.info("SA{} server stats after the two-client part: {}", paper ? 4 : 3,
                test.side.console("unified stats"));
        if (host) backpressure(port);
        if (paper && host) paperOnly(port);
        LOGGER.info("[server-runtime] SA{} {} race {} over dedicated TCP; harness BUSY retries {}; forced-BUSY "
                + "misses {}", paper ? 4 : 3, me, result.status(), harnessRetries, forcedMisses);
    }

    // ---- SA4.1: gesture backpressure and effective authorization, host alone (Fabric and Paper) ----

    private long[] gestures() {
        return ctx.computeOnClient(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks
                .gestureCountersForDevelopment());
    }

    private long sentActions() {
        return ctx.computeOnClient(mc -> ShulkerAccessClient.sentActionsForDevelopment());
    }

    private boolean gestureRunning() {
        return ctx.computeOnClient(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks
                .gestureRunningForDevelopment());
    }

    /**
     * Provokes real BUSY answers: before an action frame that {@code more} still wants, the client first sends eight
     * observation requests for a wrong container (each answered STALE, nothing issued). With
     * {@code limits.shulker_access_tick_micros} at its minimum they spend the tick's Shulker Access time budget (SA4.1:
     * Shulker Access frames no longer use {@code limits.max_tick_micros}), so the server refuses the
     * gesture's own frame, which follows them in the same tick, with BUSY before reading it. Null removes the hook.
     */
    private void induce(java.util.function.BooleanSupplier more) {
        ctx.runOnClient(mc -> ShulkerAccessClient.beforeActionForDevelopment(more == null ? null : () -> {
            if (!more.getAsBoolean()) return;
            var menu = net.minecraft.client.Minecraft.getInstance().player.containerMenu;
            for (int i = 0; i < 8; i++) {
                CompanionClient.shulker(new Message.SaStateRequest(ShulkerAccessClient.nextRequestIdForDevelopment(),
                        menu.containerId + 1, menu.getStateId(), source));
            }
        }));
    }

    /** Induces BUSY until the gestures have recovered {@code times} more times (each recovery is a real BUSY). */
    private void induceRecoveries(int times) {
        long base = gestures()[4];
        induce(() -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks.gestureCountersForDevelopment()[4]
                < base + times);
    }

    /** A real drag that returns as soon as the buttons are released (the gesture may still be running). */
    private void dragAndRelease(List<int[]> path, boolean shift, int button) {
        double scale = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos(path.getFirst()[0] * scale, path.getFirst()[1] * scale);
        ctx.waitTicks(2);
        if (shift) ctx.getInput().holdShift();
        ctx.runOnClient(mc -> PaperTabsScenario.button(mc, button, true));
        for (int[] at : path) {
            ctx.getInput().setCursorPos(at[0] * scale, at[1] * scale);
            ctx.waitTicks(1);
        }
        ctx.runOnClient(mc -> PaperTabsScenario.button(mc, button, false));
        if (shift) ctx.getInput().releaseShift();
    }

    private void waitGestureEnd() {
        ctx.waitFor(mc -> !ShulkerAccessClient.busy()
                && !unified.qol.feature.shulkeraccess.ShulkerAccessHooks.gestureRunningForDevelopment(), 600);
        ctx.waitTicks(8);
    }

    private String report() {
        return String.join(" | ", test.side.console("unified player Sa3Host"));
    }

    /** The parent holds only the scenario's box (slot 0), and the player and the box hold exactly {@code items}. */
    private void conserved(java.util.Map<String, Integer> items, String what) {
        check(onlyTheBox(test.side.console("data get block 0 100 2 Items")), what + ": the hidden parent holds only the box");
        var now = mine();
        check(now.equals(items), what + ": every item conserved: before " + items + " after " + now);
    }

    /**
     * SA4.1 [Approved 2026-12-19, PO] in a real game, the host alone over TCP: the production client recovers gestures
     * from real BUSY answers (Shift-drag, right-drag, wheel), stops after its bounded budget, and stops a recovery when
     * authorization, the selected tab, the menu or the material it meant to move changes; an unknown outcome is never
     * retried. {@code /unified player} reports effective access as it changes. After every part the hidden parent holds
     * only the box and every item is conserved.
     */
    private void backpressure(int port) {
        String replace = "item replace block 0 100 2 container.0 with " + Sa1FabricScenario.RICH_BOX;
        source = CHEST;
        test.connect(port);
        ctx.waitFor(mc -> CompanionClient.shulkerAccess(), 300);
        test.side.command("clear Sa3Host");
        test.side.command("gamemode survival Sa3Host");
        test.side.command("setblock 1 100 2 air");
        test.side.command("setblock 0 101 2 air");
        test.side.command("setblock 0 100 3 air");
        test.side.command("setblock 0 100 2 air");
        test.side.command("setblock 0 100 2 chest[facing=north]");
        test.side.command(replace);
        test.side.command("tp Sa3Host 0.5 100 0.5 0 29");
        ctx.waitTicks(10);
        // Effective authorization: permitted before connecting.
        String now = report();
        check(now.contains("Shulker Access now: available") && now.contains("Permission now: yes"),
                "SA4.1 report: permitted before connecting: " + now);
        // Before any revision is taken: a live configuration change drops every revision (by design).
        test.side.console("unified config set limits.shulker_access_tick_micros 50");
        open();
        selectBoxTab();
        ctx.runOnClient(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks.resetGesturesForDevelopment());
        var items = mine();
        try {
            // 1. Shift-drag every cell out with real BUSY answers: recovered, every stack moved exactly once.
            induceRecoveries(2);
            drag(cells(), true, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
            induce(null);
            long[] c = gestures();
            LOGGER.info("SA4.1 Shift-drag with induced BUSY: sent {} skipped {} stopped {} observations {} recovered {} "
                    + "exhausted {} recovery stops {}", c[0], c[1], c[2], c[3], c[4], c[5], c[6]);
            check(c[4] >= 2 && c[5] == 0, "Shift-drag: real BUSY answers recovered (" + c[4] + "), none exhausted");
            check(boxContents().stream().allMatch(ItemStack::isEmpty), "Shift-drag after recovery moved every stack out: "
                    + boxContents());
            conserved(items, "Shift-drag recovery");
            // 2. And back in, with BUSY again.
            induceRecoveries(1);
            drag(playerSlots(), true, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
            induce(null);
            check(playerSlots().isEmpty(), "Shift-drag in after recovery moved every stack back");
            conserved(items, "Shift-drag in recovery");
            ctx.takeScreenshot("sa41-shift-drag-recovered-" + me);
            // 3. Right-drag distribution: exactly one dirt per cell despite BUSY.
            test.side.command("give Sa3Host minecraft:dirt 8");
            ctx.waitTicks(8);
            items = mine();
            press(slotCenter(playerSlotWith(Items.DIRT)));
            ctx.waitTicks(10);
            long recoveredBefore = gestures()[4];
            induceRecoveries(1);
            List<int[]> right = List.of(cellCenter(20), cellCenter(21), cellCenter(22), cellCenter(23));
            drag(right, false, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT);
            induce(null);
            check(gestures()[4] > recoveredBefore && carried().is(Items.DIRT) && carried().getCount() == 4
                    && boxContents().subList(20, 24).stream().allMatch(i -> i.is(Items.DIRT) && i.getCount() == 1),
                    "right-drag after recovery placed exactly one dirt per cell: " + carried() + " "
                            + boxContents().subList(20, 24));
            drag(right, false, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
            check(carried().is(Items.DIRT) && carried().getCount() == 8, "left-drag collected the dirt back: " + carried());
            conserved(items, "right-drag recovery");
            press(slotCenter(emptyPlayerSlot()));
            // 4. Rapid wheel transfers: five steps push exactly five items despite BUSY.
            int dirtSlot = playerSlotWith(Items.DIRT);
            recoveredBefore = gestures()[4];
            int boxDirt = boxCount(Items.DIRT);
            induceRecoveries(2);
            wheel(slotCenter(dirtSlot), -5);
            induce(null);
            check(gestures()[4] > recoveredBefore && boxCount(Items.DIRT) == boxDirt + 5
                    && playerCount(Items.DIRT) == 3, "wheel after recovery pushed exactly five: box "
                    + boxCount(Items.DIRT) + " player " + playerCount(Items.DIRT));
            items = mine();
            // 5. Recovery budget exhausted: BUSY on every attempt; one step tried 1 + MAX_STEP_BUSY times, then stop.
            long sentBefore = sentActions();
            long exhaustedBefore = gestures()[5];
            int filled = -1;
            for (int i = 0; i < 27 && filled < 0; i++) if (!boxContents().get(i).isEmpty()) filled = i;
            check(filled >= 0, "a filled cell for the exhaustion case");
            induce(() -> true);
            drag(List.of(cellCenter(filled), cellCenter(filled == 26 ? 25 : filled + 1)), true,
                    com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
            induce(null);
            long attempts = sentActions() - sentBefore;
            check(gestures()[5] == exhaustedBefore + 1 && attempts == 5, "exhausted after one step was tried 1 + 4 times ("
                    + attempts + " action frames), no retry storm");
            conserved(items, "exhausted recovery");
            // 6-9. Changes while a step waits for its retry: each stops the recovery; nothing more is sent.
            ctx.runOnClient(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks
                    .holdGestureRecoveryForDevelopment(true));
            // 6. Authorization revoked during recovery.
            long stops = gestures()[6];
            induceRecoveries(1);
            dragAndRelease(cells().subList(0, 6), true, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
            ctx.waitFor(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks.gestureRecoveringForDevelopment(), 200);
            induce(null);
            long sentAtHold = sentActions();
            revoke("Sa3Host");
            ctx.waitFor(mc -> !CompanionClient.shulkerAccess(), 200);
            now = report();
            check(now.contains("Shulker Access now: unavailable, not permitted now") && now.contains("Permission now: no"),
                    "SA4.1 report: revoked during the session: " + now);
            ctx.runOnClient(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks
                    .holdGestureRecoveryForDevelopment(false));
            ctx.waitTicks(10);
            check(!gestureRunning() && gestures()[6] == stops + 1 && sentActions() == sentAtHold,
                    "revocation during recovery stopped it, nothing more sent");
            grant("Sa3Host");
            ctx.waitFor(mc -> CompanionClient.shulkerAccess(), 200);
            now = report();
            check(now.contains("Shulker Access now: available"), "SA4.1 report: granted again during the session "
                    + "(renegotiated through the existing lifecycle): " + now);
            closeParent();
            open();
            conserved(items, "revocation during recovery");
            selectBoxTab();
            ctx.runOnClient(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks
                    .holdGestureRecoveryForDevelopment(true));
            // 7. The selected tab changes during recovery (a second box in the chest gives a second tab).
            test.side.command("item replace block 0 100 2 container.1 with minecraft:shulker_box");
            ctx.waitTicks(10);
            stops = gestures()[6];
            induceRecoveries(1);
            dragAndRelease(cells().subList(0, 6), true, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
            ctx.waitFor(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks.gestureRecoveringForDevelopment(), 200);
            induce(null);
            sentAtHold = sentActions();
            ctx.runOnClient(mc -> activate(unified.qol.feature.inventorytabs.InventoryTabsHooks
                    .session(ClientEra.screen(mc)).visibleButtons().stream().filter(b -> b.slot() == 1).findFirst().orElseThrow()));
            ctx.waitTicks(4);
            ctx.runOnClient(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks
                    .holdGestureRecoveryForDevelopment(false));
            ctx.waitTicks(10);
            check(!gestureRunning() && gestures()[6] == stops + 1 && sentActions() == sentAtHold,
                    "a tab change during recovery stopped it, nothing more sent");
            test.side.command("item replace block 0 100 2 container.1 with minecraft:air");
            ctx.waitTicks(10);
            closeParent();
            open();
            conserved(items, "tab change during recovery");
            selectBoxTab();
            ctx.runOnClient(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks
                    .holdGestureRecoveryForDevelopment(true));
            // 8. The menu closes during recovery.
            stops = gestures()[6];
            induceRecoveries(1);
            dragAndRelease(cells().subList(0, 6), true, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
            ctx.waitFor(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks.gestureRecoveringForDevelopment(), 200);
            induce(null);
            sentAtHold = sentActions();
            ctx.runOnClient(mc -> mc.player.closeContainer());
            ctx.waitTicks(4);
            ctx.runOnClient(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks
                    .holdGestureRecoveryForDevelopment(false));
            ctx.waitTicks(10);
            check(!gestureRunning() && sentActions() == sentAtHold, "menu closure during recovery: nothing more sent");
            open();
            conserved(items, "menu closure during recovery");
            selectBoxTab();
            ctx.runOnClient(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks
                    .holdGestureRecoveryForDevelopment(true));
            // 9. The material the step meant to move changes during recovery (another box in the source slot).
            induceRecoveries(1);
            dragAndRelease(cells().subList(0, 6), true, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
            ctx.waitFor(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks.gestureRecoveringForDevelopment(), 200);
            induce(null);
            sentAtHold = sentActions();
            var player = playerInventory();
            test.side.command("item replace block 0 100 2 container.0 with minecraft:shulker_box");
            ctx.waitTicks(6);
            ctx.runOnClient(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks
                    .holdGestureRecoveryForDevelopment(false));
            ctx.waitTicks(10);
            check(!gestureRunning() && sentActions() == sentAtHold && boxContents().stream().allMatch(ItemStack::isEmpty)
                    && player.equals(playerInventory()), "a changed source during recovery: the step was not rebuilt "
                    + "against the new box, nothing more sent, nothing moved");
            test.side.command(replace);
            ctx.waitTicks(10);
            closeParent();
            open();
            items = mine(); // the test's own replacements above discarded the old box and its contents
            selectBoxTab();
            // 10. An unknown outcome is never retried.
            long recovered = gestures()[4];
            sentBefore = sentActions();
            ctx.runOnClient(mc -> ShulkerAccessClient.holdAnswersForDevelopment(true));
            dragAndRelease(cells().subList(0, 2), true, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
            ctx.waitTicks(130); // past the 5 s unknown deadline
            check(ctx.computeOnClient(mc -> ShulkerAccessClient.lastForDevelopment()) == ShulkerAccessClient.Last.UNKNOWN,
                    "a held answer became an unknown outcome");
            ctx.runOnClient(mc -> ShulkerAccessClient.releaseAnswersForDevelopment());
            ctx.waitTicks(10);
            check(!gestureRunning() && sentActions() - sentBefore == 1 && gestures()[4] == recovered,
                    "an unknown outcome stopped the gesture without any retry or recovery");
            closeParent();
            open();
            ctx.waitTicks(10);
            // Applied or not, the server's state conserves every item; the client shows that state.
            conserved(items, "unknown outcome");

            // 11. SA4.1 final qualification: a single cell click (empty cursor: EXTRACT, not a gesture) answered BUSY
            // is recovered through the same bounded contract; exhausted, it stops after 1 + 4 attempts, nothing applied.
            selectBoxTab();
            ctx.waitFor(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks.canActNowForDevelopment(CHEST), 200);
            int cell = 0;
            while (boxContents().get(cell).isEmpty()) cell++;
            ItemStack clicked = boxContents().get(cell).copy();
            long clickRecoveredBefore = gestures()[4];
            sentBefore = sentActions();
            induceRecoveries(1);
            press(cellCenter(cell));
            waitGestureEnd();
            induce(null);
            LOGGER.info("SA4.1 single click with induced BUSY: actions sent {}, recovered {}, cursor {}",
                    sentActions() - sentBefore, gestures()[4] - clickRecoveredBefore, carried());
            check(gestures()[4] >= clickRecoveredBefore + 1, "single click: a real BUSY was recovered");
            check(ItemStack.matches(carried(), clicked) && boxContents().get(cell).isEmpty(),
                    "single click: its own EXTRACT applied exactly once after the BUSY");
            press(cellCenter(cell)); // the stack back (a plain left click with a cursor stack)
            waitGestureEnd();
            check(carried().isEmpty() && ItemStack.matches(boxContents().get(cell), clicked), "single click: put back");
            ctx.waitFor(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks.canActNowForDevelopment(CHEST), 200);
            long clickExhaustedBefore = gestures()[5];
            sentBefore = sentActions();
            induce(() -> true);
            press(cellCenter(cell));
            waitGestureEnd();
            induce(null);
            check(sentActions() - sentBefore == 1 + 4 && gestures()[5] == clickExhaustedBefore + 1 && carried().isEmpty()
                    && ItemStack.matches(boxContents().get(cell), clicked),
                    "single click: exactly 1 + 4 attempts under constant BUSY, then stopped, nothing applied ("
                            + (sentActions() - sentBefore) + " sent)");
            conserved(items, "single click recovery");
            quickRecovery(items);
        } finally {
            induce(null);
            ctx.runOnClient(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks
                    .holdGestureRecoveryForDevelopment(false));
            test.side.console("unified config set limits.shulker_access_tick_micros "
                    + unified.protocol.server.CompanionConfig.DEFAULT_SHULKER_ACCESS_MICROS);
        }
        // Effective authorization while the provider changes.
        test.side.console("unified config set providers.shulker_access false");
        ctx.waitFor(mc -> !CompanionClient.shulkerAccess(), 200);
        now = report();
        check(now.contains("Shulker Access now: unavailable, the provider is off"), "SA4.1 report: provider off: " + now);
        test.side.console("unified config set providers.shulker_access true");
        ctx.waitFor(mc -> CompanionClient.shulkerAccess(), 200);
        now = report();
        check(now.contains("Shulker Access now: available"), "SA4.1 report: provider on again: " + now);
        ctx.takeScreenshot("sa41-backpressure-final-" + me);
        LOGGER.info("SA4.1 backpressure over {}: verified; gesture counters {}", paper ? "Paper" : "Fabric",
                java.util.Arrays.toString(gestures()));
        closeParent();
        test.disconnect();
    }

    /**
     * SA5: the clicks and keys outside the gestures. A digit typed in the search field never swaps the cell under the
     * pointer; the number key and Alt + click on a box in the chest's own grid recover from a real BUSY exactly like a
     * cell click (SA4.1's contract), and stop after 1 + 4 attempts, or when what they meant to move changes.
     */
    private void quickRecovery(java.util.Map<String, Integer> items) {
        int cell = 0;
        while (boxContents().get(cell).isEmpty()) cell++;
        ItemStack stack = boxContents().get(cell).copy();
        int hotbar = emptyHotbar();
        check(hotbar >= 0, "an empty hotbar slot");
        int digit = com.mojang.blaze3d.platform.InputConstants.KEY_1 + hotbar;
        // Typing.
        waitActNow();
        press(searchField());
        hover(cellCenter(cell));
        long sentBefore = sentActions();
        ctx.getInput().typeChar('0' + hotbar + 1);
        key(digit);
        check(sentActions() == sentBefore && ItemStack.matches(boxContents().get(cell), stack),
                "a digit typed in the search field moved nothing");
        for (int i = 0; i < 4; i++) ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE);
        ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_RETURN);
        ctx.waitTicks(4);
        // Number key.
        waitActNow();
        hover(cellCenter(cell));
        long recovered = gestures()[4];
        induceRecoveries(1);
        ctx.getInput().pressKey(digit);
        waitGestureEnd();
        induce(null);
        check(gestures()[4] == recovered + 1 && boxContents().get(cell).isEmpty() && ItemStack.matches(ctx.computeOnClient(
                mc -> mc.player.getInventory().getItem(hotbar).copy()), stack), "number key: swapped once after a BUSY");
        waitActNow();
        ctx.getInput().pressKey(digit);
        waitGestureEnd();
        check(ItemStack.matches(boxContents().get(cell), stack), "number key: swapped back");
        conserved(items, "number key recovery");
        // Alt + click, on the box in the chest's own grid.
        closeParent();
        open();
        check(!viewShown(), "the chest shows its own grid");
        hover(slotCenter(CHEST));
        ctx.getInput().holdAlt();
        try {
            ctx.getInput().scroll(-1); // selects a stack and asks for the revision
            ctx.waitTicks(4);
            waitActNow();
            int selected = ctx.computeOnClient(mc -> unified.qol.core.item.ShulkerSelection.of(
                    mc.player.containerMenu.getSlot(CHEST).getItem()));
            ItemStack chosen = boxContents().get(selected).copy();
            // Constant BUSY first: nothing applied.
            sentBefore = sentActions();
            long exhausted = gestures()[5];
            induce(() -> true);
            ctx.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
            waitGestureEnd();
            induce(null);
            check(sentActions() - sentBefore == 1 + 4 && gestures()[5] == exhausted + 1 && carried().isEmpty(),
                    "Alt + click: 1 + 4 attempts under constant BUSY, nothing applied");
            conserved(items, "Alt + click exhausted");
            waitActNow();
            recovered = gestures()[4];
            induceRecoveries(1);
            ctx.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
            waitGestureEnd();
            induce(null);
            check(gestures()[4] == recovered + 1 && ItemStack.matches(carried(), chosen)
                    && boxContents().get(selected).isEmpty(), "Alt + left-click: taken once after a BUSY");
            // Insertion.
            waitActNow();
            recovered = gestures()[4];
            induceRecoveries(1);
            ctx.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT);
            waitGestureEnd();
            induce(null);
            check(gestures()[4] == recovered + 1 && carried().isEmpty(), "Alt + right-click: put back once after a BUSY");
            conserved(items, "Alt + click recovery");
            // The cursor changes while the click waits: it is not planned again.
            waitActNow();
            ctx.runOnClient(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks
                    .holdGestureRecoveryForDevelopment(true));
            induceRecoveries(1);
            ctx.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
            ctx.waitFor(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks.gestureRecoveringForDevelopment(), 200);
            induce(null);
            sentBefore = sentActions();
            test.side.command("item replace block 0 100 2 container.5 with minecraft:emerald");
            ctx.waitTicks(6);
            ctx.runOnClient(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks
                    .holdGestureRecoveryForDevelopment(false));
            ctx.waitTicks(10);
            check(!gestureRunning() && sentActions() == sentBefore && carried().isEmpty(),
                    "Alt + click: a chest changed by someone else during the wait stopped it, nothing sent");
            test.side.command("item replace block 0 100 2 container.5 with minecraft:air");
            ctx.waitTicks(6);
            conserved(items, "Alt + click interrupted");
        } finally {
            ctx.getInput().releaseAlt();
        }
        LOGGER.info("SA5 quick recovery over {}: typing, number key and Alt + click verified", paper ? "Paper" : "Fabric");
    }

    private void waitActNow() {
        ctx.waitFor(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks.canActNowForDevelopment(CHEST), 200);
    }

    private int[] searchField() {
        return ctx.computeOnClient(mc -> {
            var field = ((unified.qol.feature.inventorysearch.InventorySearchHolder) ClientEra.screen(mc))
                    .qolUnified$searchSession().fieldWidget();
            return new int[] {field.getX() + 7, field.getY() + 6};
        });
    }

    /** The player's inventory slot by slot (count, item, components), for exact comparison. */
    private List<String> playerInventory() {
        return ctx.computeOnClient(mc -> {
            List<String> out = new java.util.ArrayList<>();
            var inv = mc.player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack s = inv.getItem(i);
                out.add(s.getCount() + " " + s.getItem() + " " + s.getComponentsPatch());
            }
            return out;
        });
    }

    // ---- SA4: Paper-only counterexamples (host alone, after the two-client part) ----

    private String fixture(String command) {
        String reply = String.join(" ", test.side.console("sa4 " + command));
        check(reply.contains("SA4 ") && !reply.contains("SA4 error"), "fixture " + command + ": " + reply);
        return reply;
    }

    private int count(String what) {
        String reply = fixture(what.equals("total") ? "total" : "count " + what);
        var m = java.util.regex.Pattern.compile("SA4 (?:total|count \\S+) (\\d+)").matcher(reply);
        check(m.find(), "count reply " + reply);
        return Integer.parseInt(m.group(1));
    }

    private ShulkerStatus observeStatus() {
        int id = ctx.computeOnClient(mc -> {
            var menu = mc.player.containerMenu;
            int next = ShulkerAccessClient.nextRequestIdForDevelopment();
            check(CompanionClient.shulker(new Message.SaStateRequest(next, menu.containerId, menu.getStateId(), source)),
                    "sent observation request");
            return next;
        });
        ctx.waitFor(mc -> ShulkerAccessClient.answerForDevelopment(id) != null, 200);
        return ctx.computeOnClient(mc -> ShulkerAccessClient.answerForDevelopment(id) instanceof Message.SaState s
                ? s.status() : ((Message.SaResult) ShulkerAccessClient.answerForDevelopment(id)).status());
    }

    private String parent() {
        return String.join("\n", test.side.console("data get block 0 100 2 Items"));
    }

    /** One extraction and its return; returns the extraction's status and leaves the cursor as the server left it. */
    /**
     * One raw action on a fresh observation, used to set up the Paper counterexamples. BUSY (not applied, token unused)
     * is an infrastructure retry, at most four times, logged and counted; production gestures never use this helper.
     */
    private ShulkerStatus act(ShulkerOp op) {
        ShulkerStatus status = move(observe().token(), op).status();
        for (int retry = 0; retry < 4 && status == ShulkerStatus.BUSY; retry++) {
            harnessRetries++;
            LOGGER.info("SA4.1 harness retry: raw {} answered BUSY (nothing applied)", op);
            ctx.waitTicks(4);
            status = move(observe().token(), op).status();
        }
        return status;
    }

    private ShulkerStatus extract() {
        return act(ShulkerOp.EXTRACT);
    }

    /**
     * SA5 (docs/qa/sa5.md): the drop gate on Paper. A stack is taken to the cursor by Unified's transaction, then the
     * player clicks outside the window: only vanilla and Paper code runs. A plugin that cancels
     * {@code PlayerDropItemEvent} gets the stack given back when there is room, and lost when the inventory is full;
     * one that cancels {@code ItemSpawnEvent} always loses it. So no drop Unified builds on the platform's own path can
     * promise conservation, and one that skips these events would bypass protection plugins.
     */
    private void dropCounterexamples(String replace) {
        for (String mode : List.of("off", "cancel", "cancel-full", "spawn")) {
            test.side.command("clear Sa3Host");
            test.side.command("kill @e[type=item]");
            test.side.command(replace);
            if (mode.equals("cancel-full")) test.side.command("give Sa3Host minecraft:cobblestone " + 36 * 64);
            ctx.waitTicks(5);
            open();
            int swords = count("diamond_sword");
            check(extract() == ShulkerStatus.OK && carried().is(Items.DIAMOND_SWORD), "drop " + mode + ": sword carried");
            check(count("diamond_sword") == swords, "drop " + mode + ": Unified's part conserves");
            fixture("drop " + (mode.equals("cancel-full") ? "cancel" : mode));
            press(new int[] {2, 2});
            ctx.waitTicks(5);
            int after = count("diamond_sword");
            LOGGER.info("SA5 Paper drop, listener {}: swords {} -> {}, {}", mode, swords, after, fixture("drop report"));
            boolean lost = mode.equals("cancel-full") || mode.equals("spawn");
            check(carried().isEmpty() && after == (lost ? swords - 1 : swords), "drop " + mode + ": swords " + swords
                    + " -> " + after);
            ctx.runOnClient(mc -> mc.player.closeContainer());
            ctx.waitTicks(5);
        }
        test.side.command("clear Sa3Host");
        test.side.command("kill @e[type=item]");
        test.side.command(replace);
        ctx.waitTicks(5);
    }

    private void putBack() {
        ctx.waitTicks(5);
        check(act(ShulkerOp.INSERT) == ShulkerStatus.OK, "put the sword back");
        ctx.waitTicks(5);
        check(carried().isEmpty(), "cursor empty after the return");
    }

    private void paperOnly(int port) {
        String replace = "item replace block 0 100 2 container.0 with " + Sa1FabricScenario.RICH_BOX;
        test.connect(port);
        test.side.command("clear Sa3Host");
        test.side.command("gamemode survival Sa3Host");
        test.side.command("setblock 1 100 2 air");
        test.side.command("setblock 0 101 2 air");
        test.side.command("setblock 0 100 2 air");
        test.side.command("setblock 0 100 2 chest[facing=north]");
        test.side.command(replace);
        // A comparator behind the chest reads it: every Shulker Access write wakes it (BlockPhysicsEvent).
        test.side.command("setblock 0 100 3 comparator[facing=north]");
        test.side.command("tp Sa3Host 0.5 100 0.5 0 29");
        ctx.waitTicks(10);

        // The permission is independent of operator status: an operator without it has no Shulker Access.
        test.side.command("op Sa3Host");
        fixture("perm Sa3Host unset");
        ctx.waitFor(mc -> !CompanionClient.shulkerAccess(), 200);
        // (/unified player reports the negotiated grant, not the live permission: recorded in docs/qa/sa4.md.)
        ctx.waitTicks(10);
        check(!ctx.computeOnClient(mc -> CompanionClient.shulkerAccess()),
                "an operator without unified.shulker_access has no Shulker Access");
        grant("Sa3Host");
        ctx.waitFor(mc -> CompanionClient.shulkerAccess(), 200);
        String validate = String.join(" ", test.side.console("unified validate"));
        check(validate.contains("[PASS] Provider shulker_access") && validate.contains("attached on a qualified Paper build"),
                "validate reports the attached adapter: " + validate);
        open();

        // Callbacks between writes and externally observed partial commits: the comparator's BlockPhysicsEvent
        // listeners run inside Unified's notification after the commit; every total they see is the full one.
        check(fixture("physics 0 100 3 0 100 2").contains("watching COMPARATOR reading CHEST"), "comparator watched");
        int total = count("total");
        int swords = count("diamond_sword");
        String before = parent();
        check(extract() == ShulkerStatus.OK && carried().is(Items.DIAMOND_SWORD), "extraction with a comparator");
        putBack();
        String report = fixture("physics report");
        var m = java.util.regex.Pattern.compile("events=(\\d+) totals=\\[([0-9, ]*)]").matcher(report);
        check(m.find() && Integer.parseInt(m.group(1)) >= 2, "the comparator woke during both writes: " + report);
        for (String seen : m.group(2).split(",\\s*")) {
            check(Integer.parseInt(seen.trim()) == total, "no listener observed a partial commit: " + report);
        }
        check(before.equals(parent()) && count("total") == total, "comparator round trip conserved everything");

        // A physics listener that changes an unrelated slot after the commit: the move stands, the change stays.
        fixture("physics mutate 5 emerald");
        check(extract() == ShulkerStatus.OK, "extraction with an unrelated callback change");
        check(count("emerald") == 1 && count("total") == total + 1 && count("diamond_sword") == swords,
                "the listener's own change is kept, nothing duplicated or lost");
        putBack();
        test.side.command("item replace block 0 100 2 container.5 with minecraft:air");
        ctx.waitTicks(5);
        fixture("physics report");
        check(before.equals(parent()), "parent back to the start");

        // A listener that replaces the source box itself after the commit: Unified never restores (no compensation
        // after anything observed the state); the read-back reports FAULT and resynchronizes.
        fixture("physics mutate 0 shulker_box");
        ShulkerStatus faulted = extract();
        check(faulted == ShulkerStatus.FAULT, "a post-commit change to a written slot is a FAULT: " + faulted);
        ctx.waitTicks(10);
        check(carried().is(Items.DIAMOND_SWORD) && slot(0).is(Items.SHULKER_BOX)
                && slot(0).getOrDefault(net.minecraft.core.component.DataComponents.CONTAINER,
                        ItemContainerContents.EMPTY).equals(ItemContainerContents.EMPTY),
                "the client shows the server's state after the FAULT (sword carried, the listener's empty box)");
        check(count("diamond_sword") == swords, "no restoration duplicated the sword");
        fixture("physics report");
        // SA3 rule: a session that met a FAULT is refused everything (DENIED) until the player reconnects.
        check(observeStatus() == ShulkerStatus.DENIED, "after a FAULT the session is disabled");
        String faultReport = String.join(" | ", test.side.console("unified player Sa3Host"));
        check(faultReport.contains("unavailable, stopped for this session after a FAULT") && faultReport.contains("Permission now: yes"),
                "SA4.1: /unified player reports the session stopped by the FAULT, not a permission problem: " + faultReport);
        ctx.runOnClient(mc -> mc.player.closeContainer());
        ctx.waitTicks(5);
        test.side.command("clear Sa3Host");
        test.side.command(replace);
        fixture("physics 0 0 0 0 100 2"); // stop watching the comparator
        test.disconnect();
        test.connect(port);
        ctx.waitFor(mc -> CompanionClient.shulkerAccess(), 300);
        test.side.command("tp Sa3Host 0.5 100 0.5 0 29");
        ctx.waitTicks(10);
        open();
        before = parent();
        total = count("total");

        // Q-SA6: Unified's own cancellable event; whatever its listeners do, the engine checks the live state again.
        fixture("event cancel");
        check(extract() == ShulkerStatus.DENIED && carried().isEmpty() && before.equals(parent()), "cancelled: DENIED");
        fixture("event replace");
        check(extract() == ShulkerStatus.STALE && carried().isEmpty() && count("emerald") == 1,
                "a listener's change to another slot: STALE, nothing written");
        test.side.command("clear Sa3Host");
        ctx.runOnClient(mc -> mc.player.closeContainer());
        ctx.waitTicks(5);
        test.side.command("setblock 0 100 2 air");
        test.side.command("setblock 0 100 2 chest[facing=north]");
        test.side.command(replace);
        ctx.waitTicks(5);
        open();
        before = parent();
        fixture("event restore");
        check(extract() == ShulkerStatus.STALE && carried().isEmpty() && before.equals(parent()),
                "an equal copy in the source slot (the state looks unchanged): STALE");
        fixture("event close");
        check(extract() == ShulkerStatus.STALE && before.equals(parent()), "a listener closing the menu: STALE");
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc) == null), "the menu was closed");
        open();
        fixture("event tamper");
        check(extract() == ShulkerStatus.OK && carried().is(Items.DIAMOND_SWORD), "tampered event copies change nothing");
        putBack();
        check(before.equals(parent()) && count("total") == total, "listener scenarios conserved everything");
        String events = fixture("event report");
        check(events.contains("seen=") && events.contains("Sa3Host:EXTRACT:0:") && events.contains(":cancel")
                && events.contains(":tamper"), "the event carried player, operation and source slot: " + events);

        // Menus a plugin opened (no reach check) and plugin-owned inventories are not qualified parents.
        ctx.runOnClient(mc -> mc.player.closeContainer());
        ctx.waitTicks(5);
        fixture("open Sa3Host 0 100 2");
        ctx.waitFor(mc -> mc.player.containerMenu instanceof ChestMenu chest
                && chest.getSlot(0).getItem().is(Items.SHULKER_BOX), 200);
        ctx.waitTicks(5);
        check(observeStatus() != ShulkerStatus.OK, "a plugin-opened menu of a real chest is refused");
        ctx.runOnClient(mc -> mc.player.closeContainer());
        ctx.waitTicks(5);
        fixture("virtual Sa3Host");
        ctx.waitFor(mc -> mc.player.containerMenu instanceof ChestMenu chest
                && chest.getSlot(0).getItem().is(Items.SHULKER_BOX), 200);
        ctx.waitTicks(5);
        check(observeStatus() != ShulkerStatus.OK, "a plugin's own inventory is refused");
        ctx.runOnClient(mc -> mc.player.closeContainer());
        ctx.waitTicks(5);
        check(before.equals(parent()) && count("total") == total, "refusals wrote nothing");

        dropCounterexamples(replace);
        before = parent();
        total = count("total");

        // Revocation by permission while the menu is open, then the provider off: access ends, nothing written.
        open();
        var revoked = observe();
        revoke("Sa3Host");
        ctx.waitFor(mc -> !CompanionClient.shulkerAccess(), 200);
        grant("Sa3Host");
        ctx.waitFor(mc -> CompanionClient.shulkerAccess(), 200);
        ctx.waitTicks(5);
        check(move(revoked.token(), ShulkerOp.EXTRACT).status() == ShulkerStatus.STALE, "permission revocation: STALE");
        test.side.console("unified config set providers.shulker_access false");
        ctx.waitFor(mc -> !CompanionClient.shulkerAccess(), 200);
        check(!String.join(" ", test.side.console("unified validate")).contains("Provider shulker_access"),
                "provider off: no adapter line");
        check(before.equals(parent()) && count("total") == total, "revocation wrote nothing");
        ctx.takeScreenshot("sa4-paper-final");
        ctx.runOnClient(mc -> mc.player.closeContainer());
        test.disconnect();
        LOGGER.info("SA4 Paper counterexamples: comparator, callbacks, FAULT without restore, event, plugin menus, "
                + "permission and provider revocation verified");
    }

    /** Enter on one button; the name table drops an event only when it is a variable. */
    private static void activate(net.minecraft.client.gui.components.AbstractButton button) {
        KeyEvent enter = null;
        button.onPress(enter);
    }
}
