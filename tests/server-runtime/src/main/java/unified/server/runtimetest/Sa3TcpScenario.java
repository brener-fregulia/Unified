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

    // ---- SA3.1: Inventory Tabs over dedicated TCP ----

    /** A shown cell's centre (SA3.2: hidden parent slots are out of the screen, cells are drawn at their place). */
    private int[] cellCenter(int cell) {
        return ctx.computeOnClient(mc -> unified.qol.core.gui.ContainerViews.cellCenter(
                (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) mc.gui.screen(), cell));
    }

    private int[] slotCenter(int menuSlot) {
        return ctx.computeOnClient(mc -> {
            var screen = (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) mc.gui.screen();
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

    private void press(int[] at) {
        double scale = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos(at[0] * scale, at[1] * scale);
        ctx.waitTicks(2);
        ctx.runOnClient(mc -> PaperTabsScenario.button(mc, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,
                true));
        ctx.runOnClient(mc -> PaperTabsScenario.button(mc, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,
                false));
        ctx.waitTicks(2);
        ctx.waitFor(mc -> !unified.qol.feature.shulkeraccess.ShulkerAccessClient.busy(), 200);
        ctx.waitTicks(6);
    }

    private boolean viewShown() {
        return ctx.computeOnClient(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory
                .AbstractContainerScreen<?> screen && unified.qol.core.gui.ContainerViews.active(screen) != null);
    }

    private void selectBoxTab() {
        ctx.waitFor(mc -> unified.qol.feature.inventorytabs.InventoryTabsHooks.session(mc.gui.screen()) != null
                && unified.qol.feature.inventorytabs.InventoryTabsHooks.session(mc.gui.screen()).shown(), 100);
        int[] tab = ctx.computeOnClient(mc -> {
            var b = unified.qol.feature.inventorytabs.InventoryTabsHooks.session(mc.gui.screen()).visibleButtons()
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
        test.side.command("setblock 1 100 2 air");
        test.side.command("setblock 0 100 2 chest");
        test.side.command(replace);
        ctx.runOnClient(mc -> {
            try {
                unified.settings.api.ExperimentalFeatures.setEnabled(true);
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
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
                + boxContents() + " " + unified.qol.feature.shulkeraccess.ShulkerAccessClient.lastStatusForDevelopment());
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
                + carried() + " " + boxContents().subList(20, 24));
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
        ctx.waitFor(mc -> tabsShownOn(mc), 100);
        test.side.command("deop Sa3Host");
        ctx.waitFor(mc -> !CompanionClient.shulkerAccess(), 200);
        ctx.waitTicks(4);
        check(!tabsShown(), "unauthorized player: no tab");
        test.side.command("op Sa3Host");
        ctx.waitFor(mc -> CompanionClient.shulkerAccess(), 200);
        ctx.waitFor(mc -> tabsShownOn(mc), 100);
        check(before.equals(test.side.console("data get block 0 100 2 Items")), "availability changes wrote nothing");
        LOGGER.info("SA3.3 TCP availability: provider off, revocation while shown and unauthorized verified");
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

    private static boolean tabsShownOn(net.minecraft.client.Minecraft mc) {
        var session = unified.qol.feature.inventorytabs.InventoryTabsHooks.session(mc.gui.screen());
        return session != null && session.shown();
    }

    private boolean parentSlotsActive() {
        return ctx.computeOnClient(mc -> {
            var menu = mc.player.containerMenu;
            for (int i = 0; i < 27; i++) if (!menu.getSlot(i).isActive() || menu.getSlot(i).x < 0) return false;
            return true;
        });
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
            tabs(replace);
            parity(replace, port);
            sync.signal("done");
        } else sync.await("done");
        test.disconnect();
        barrier("left", "");
        LOGGER.info("[server-runtime] SA3 {} race {} over dedicated TCP", me, result.status());
    }
}
