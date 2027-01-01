package unified.server.runtimetest.sa2;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerListener;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import unified.qol.core.era.EraDigest;
import unified.client.era.ClientEra;
import unified.protocol.message.Message;
import unified.protocol.server.ShulkerDesk;
import unified.protocol.shulker.ShulkerAmount;
import unified.protocol.shulker.ShulkerOp;
import unified.protocol.shulker.ShulkerStatus;
import unified.qol.core.companion.CompanionClient;
import unified.qol.core.companion.IntegratedHost;
import unified.qol.core.gui.GuiAllocation;
import unified.qol.core.gui.GuiContribution;
import unified.qol.core.gui.GuiRect;
import unified.qol.core.gui.InventoryLayouts;
import unified.qol.core.item.ShulkerSelection;
import unified.qol.feature.inventorysearch.InventorySearchHolder;
import unified.qol.feature.shulkeraccess.ShulkerAccessClient;
import unified.qol.feature.shulkeraccess.ShulkerAccessHooks;
import unified.qol.mixin.ContainerScreenLayoutAccessor;
import unified.server.common.era.GameVersion;
import unified.server.common.shulker.CursorDigest;
import unified.server.common.shulker.ShulkerEngine;
import unified.server.runtimetest.sa1.Sa1FabricScenario;
import unified.test.era.TestEra;

/**
 * SA2 Shulker Access acceptance on the integrated host (shulker-access-v1.md §12, §17), against the production Unified
 * Client JAR. Every gesture goes through Fabric's simulated mouse and keyboard ({@code TestInput}: the window's own
 * input callbacks), never a direct widget call; the server's state is read on the server thread and compared with
 * {@link ItemStack#matches} (item, count and every component), never by bytes (SA1 F1).
 */
public final class Sa2FabricScenario {
    static final int LEFT = InputConstants.MOUSE_BUTTON_LEFT;
    static final int RIGHT = InputConstants.MOUSE_BUTTON_RIGHT;
    static final int MIDDLE = InputConstants.MOUSE_BUTTON_MIDDLE;
    static final String BLUE_BOX = "minecraft:blue_shulker_box";

    final ClientGameTestContext ctx;
    TestServerContext server;
    final List<String> evidence = new ArrayList<>();
    int failures;
    final String mc = GameVersion.name();

    public Sa2FabricScenario(ClientGameTestContext ctx) {
        this.ctx = ctx;
    }

    public void storage() {
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            server = world.getServer();
            TestEra.waitForChunks(world);
            cmd("gamemode survival @a");
            cmd("item replace entity @p hotbar.0 with " + Sa1FabricScenario.RICH_BOX);
            ctx.waitTicks(3);
            inspectStorage();
            rejectUnsafeSlots();
            exerciseStorage(36, 37);
            cmd("tp @a 0.5 100 0.5 0 0");
            cmd("setblock 0 99 0 stone");
            cmd("item replace entity @p enderchest.0 with " + Sa1FabricScenario.RICH_BOX);
            openEnder();
            inspectStorage();
            exerciseStorage(0, 1);
            int x = 0;
            for (String type : List.of("chest", "trapped_chest", "barrel")) {
                BlockPos pos = place(type, x++);
                fill(pos);
                open(pos);
                inspectStorage();
                exerciseStorage(0, 1);
            }
            cmd("setblock -3 100 3 chest[facing=north,type=left]");
            cmd("setblock -2 100 3 chest[facing=north,type=right]");
            fill(new BlockPos(-3, 100, 3));
            fill(new BlockPos(-2, 100, 3));
            open(new BlockPos(-2, 100, 3));
            inspectStorage();
            exerciseStorage(0, 28);
            exerciseStorage(27, 1);
            hopperStorage();
            dropBoundary();
            ctx.waitTicks(4);
            shot("storage");
        } finally {
            ShulkerEngine.faultForDevelopment(ShulkerEngine.Fault.NONE);
            server = null;
        }
        if (failures != 0) throw new AssertionError("SA3 storage failures " + failures);
    }

    private void openEnder() {
        place("ender_chest", 6);
        server.runOnServer(s -> {
            var p = player(s);
            p.getEnderChestInventory().setActiveChest((net.minecraft.world.level.block.entity.EnderChestBlockEntity)
                    p.level().getBlockEntity(new BlockPos(6, 100, 3)));
            p.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inventory, owner) ->
                    ChestMenu.threeRows(id, inventory, p.getEnderChestInventory()),
                    net.minecraft.network.chat.Component.translatable("container.enderchest")));
        });
        ctx.waitTicks(5);
        record("PA ender identity", onServer(p -> p.containerMenu instanceof ChestMenu chest
                && chest.getContainer() == p.getEnderChestInventory()), "owner's actual Ender Chest");
    }

    private void rejectUnsafeSlots() {
        var before = totals();
        boolean rejected = onServer(p -> {
            var menu = p.containerMenu;
            var original = menu.getSlot(37);
            var engine = new ShulkerEngine(owner -> true, Log.LOG);

            try {
                var alias = UnsafeSlots.alias(original);
                alias.index = 37;
                menu.slots.set(37, alias);
                menu.broadcastChanges();
                if (engine.issue(p, new Message.SaStateRequest(1, menu.containerId, menu.getStateId(), 36))
                        .status() != ShulkerStatus.INVALID) return false;
                var rejecting = UnsafeSlots.rejecting(original);
                rejecting.index = 37;
                menu.slots.set(37, rejecting);
                for (int pass = 0; pass < 2; pass++) {
                    try {
                        rejecting.set(ItemStack.EMPTY);
                        return false;
                    } catch (IllegalStateException expected) {
                        menu.broadcastChanges();
                        if (engine.issue(p, new Message.SaStateRequest(1, menu.containerId, menu.getStateId(), 36))
                                .status() != ShulkerStatus.INVALID) return false;
                    }
                }
                return true;
            } finally {
                menu.slots.set(37, original);
                menu.broadcastChanges();
            }
        });
        record("storage alias and persistent setter", rejected && sameTotals(before, totals()),
                "incompatible physical mappings refused before mutation");
    }

    private void hopperStorage() {
        // The hopper pushes into the chest, which can install an optimized inventory implementation.
        cmd("setblock 0 101 3 hopper");
        cmd("item replace block 0 101 3 container.0 with minecraft:gravel 2");
        ctx.waitTicks(24);
        open(new BlockPos(0, 100, 3));
        inspectStorage();
        var before = totals();
        boolean safe = onServer(p -> {
            var menu = (ChestMenu) p.containerMenu;
            Object items = field(menu.getContainer(), "items");
            var engine = new ShulkerEngine(owner -> true, Log.LOG);
            var issue = engine.issue(p, new Message.SaStateRequest(1, menu.containerId, menu.getStateId(), 0));
            Log.info("SA3 hopper backing " + items.getClass() + " " + issue.status());
            return menu.slots.stream().anyMatch(slot -> slot.getItem().is(Items.GRAVEL))
                    && (items.getClass() == NonNullList.class ? issue.status() == ShulkerStatus.OK
                    : issue.status() == ShulkerStatus.INVALID && lithiumIsNotCallbackFree(items));
        });
        record("storage hopper", safe && sameTotals(before, totals()), "actual hopper transfer and storage eligibility");
    }

    /** SA5: the drop gate's counterexamples. */
    private void dropBoundary() {
        var before = totals();
        List<String> failed = onServer(p -> DropBoundary.failures(p, Log::info));
        record("SA5 drop boundary", failed.isEmpty() && sameTotals(before, totals()),
                "no order of removal and spawn has a safe boundary " + failed);
    }

    /**
     * SA5: why Lithium's list stays unsupported, on its real class. Writing through it runs Lithium's change listener
     * between two cells of one publication; writing around it leaves its counters wrong.
     */
    @SuppressWarnings("unchecked")
    private static boolean lithiumIsNotCallbackFree(Object items) {
        try {
            var list = (List<ItemStack>) items;
            var hook = items.getClass().getDeclaredField("nextInventoryModificationCallback");
            hook.setAccessible(true);
            Object previous = hook.get(items);
            List<String> seen = new ArrayList<>();
            hook.set(items, java.lang.reflect.Proxy.newProxyInstance(hook.getType().getClassLoader(),
                    new Class<?>[] {hook.getType()}, (proxy, method, args) -> {
                        seen.add(method.getName() + " 20=" + list.get(20) + " 21=" + list.get(21));
                        return null;
                    }));
            ItemStack was20 = list.get(20);
            ItemStack was21 = list.get(21);
            list.set(20, new ItemStack(Items.FLINT, 3));
            boolean between = seen.size() == 1 && list.get(20).is(Items.FLINT) && list.get(21).isEmpty();
            list.set(21, new ItemStack(Items.FLINT, 4));
            list.set(20, was20);
            list.set(21, was21);
            hook.set(items, previous);
            int counted = (int) field(items, "occupiedSlots");
            var raw = (List<ItemStack>) field(items, "list");
            raw.set(20, new ItemStack(Items.FLINT, 3));
            boolean wrong = (int) field(items, "occupiedSlots") == counted
                    && list.stream().filter(s -> !s.isEmpty()).count() == counted + 1;
            raw.set(20, was20);
            Log.info("SA5 lithium callback between writes " + between + " " + seen + "; counters wrong around it " + wrong);
            return between && wrong && was20.isEmpty() && was21.isEmpty();
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    void exerciseStorage(int source, int other) {
        ItemStack original = serverSlot(source);
        Log.info("SA3 exercise " + onServer(p -> p.containerMenu.getSlot(source).container.getClass()) + " " + source);
        for (ShulkerOp op : ShulkerOp.values()) {
            var faults = new ArrayList<>(List.of(ShulkerEngine.Fault.BEFORE, ShulkerEngine.Fault.BETWEEN_WRITES,
                    ShulkerEngine.Fault.CURSOR, ShulkerEngine.Fault.READ_BACK, ShulkerEngine.Fault.NOTIFICATION,
                    ShulkerEngine.Fault.NONE));
            if (op == ShulkerOp.QUICK_MOVE_OUT) {
                faults.add(ShulkerEngine.Fault.SECOND);
                faults.add(ShulkerEngine.Fault.THIRD);
            }
            for (var fault : faults) {
                onServer(p -> {
                    var menu = p.containerMenu;
                    for (var slot : menu.slots) {
                        if (slot.container == p.getInventory() && slot.getContainerSlot() < 36) slot.set(ItemStack.EMPTY);
                    }
                    menu.getSlot(source).set(original.copy());
                    menu.getSlot(other).set(op == ShulkerOp.QUICK_MOVE_OUT ? new ItemStack(Items.COBBLESTONE, 62)
                            : new ItemStack(Items.DIRT, 3));
                    menu.setCarried(op == ShulkerOp.INSERT || op == ShulkerOp.SWAP
                            ? new ItemStack(Items.FLINT, 3) : ItemStack.EMPTY);
                    menu.broadcastChanges();
                    return true;
                });
                var before = totals();
                var status = onServer(p -> {
                    var menu = p.containerMenu;
                    var engine = new ShulkerEngine(owner -> owner == p, Log.LOG);
                    var token = engine.issue(p, new Message.SaStateRequest(1, menu.containerId, menu.getStateId(), source));
                    if (token.status() != ShulkerStatus.OK) throw new AssertionError("storage token " + token);
                    var action = new Message.SaAction(2, 1, menu.containerId, menu.getStateId(),
                            CursorDigest.of(menu.getCarried(), CursorDigest.server(p)), op, source,
                            op == ShulkerOp.QUICK_MOVE_IN ? 255 : op == ShulkerOp.INSERT ? 10 : 4,
                            op == ShulkerOp.QUICK_MOVE_IN ? other : op == ShulkerOp.SWAP_PLAYER ? 8 : 0,
                            ShulkerAmount.ALL);
                    boolean notification = fault == ShulkerEngine.Fault.NOTIFICATION;
                    var listener = new ContainerListener() {
                        boolean observed;

                        @Override
                        public void slotChanged(AbstractContainerMenu changed, int slot, ItemStack stack) {
                            if (slot != source) return;
                            if (!sameTotals(before, totals(p)) || ItemStack.matches(original, changed.getSlot(source).getItem())) {
                                throw new AssertionError("partial publication");
                            }
                            if (engine.apply(p, token.binding(), action).status() != ShulkerStatus.DENIED) {
                                throw new AssertionError("recursive mutation");
                            }
                            observed = true;
                            throw new IllegalStateException("test listener failed after observing the commit");
                        }

                        @Override
                        public void dataChanged(AbstractContainerMenu changed, int id, int value) {}
                    };
                    if (notification) menu.addSlotListener(listener);
                    else ShulkerEngine.faultForDevelopment(fault);
                    try {
                        var outcome = engine.apply(p, token.binding(), action);
                        if (notification && !listener.observed) throw new AssertionError("missing notification");
                        return outcome.status();
                    } finally {
                        if (notification) menu.removeSlotListener(listener);
                        ShulkerEngine.faultForDevelopment(ShulkerEngine.Fault.NONE);
                    }
                });
                boolean committed = fault == ShulkerEngine.Fault.NONE || fault == ShulkerEngine.Fault.NOTIFICATION;
                var expected = fault == ShulkerEngine.Fault.NOTIFICATION ? ShulkerStatus.FAULT
                        : committed ? ShulkerStatus.OK : ShulkerStatus.UNAVAILABLE;
                record("storage " + op + " " + fault, sameTotals(before, totals()) && status == expected
                        && ItemStack.matches(original, serverSlot(source)) != committed
                        && boxComponentsKept(original, serverSlot(source)), "physical totals and source, " + status);
            }
        }
        exerciseSa35(source, original);
    }

    /**
     * SA3.5 (Q-SA34-2) under every injected fault: an offhand swap (the offhand's own publication cell) and an even
     * split over two cells and two player slots (the box and two parent changes, so SECOND and THIRD abort inside the
     * publication). A committed write changes the source; an aborted one leaves every place, offhand included, as it
     * was; the totals (the player's whole inventory, offhand included) never change.
     */
    void exerciseSa35(int source, ItemStack original) {
        for (String kind : List.of("offhand", "spread")) {
            for (var fault : List.of(ShulkerEngine.Fault.BEFORE, ShulkerEngine.Fault.BETWEEN_WRITES,
                    ShulkerEngine.Fault.SECOND, ShulkerEngine.Fault.THIRD, ShulkerEngine.Fault.CURSOR,
                    ShulkerEngine.Fault.READ_BACK, ShulkerEngine.Fault.NOTIFICATION, ShulkerEngine.Fault.NONE)) {
                boolean spread = kind.equals("spread");
                if (!spread && (fault == ShulkerEngine.Fault.SECOND || fault == ShulkerEngine.Fault.THIRD)) continue;
                int[] players = onServer(p -> {
                    var menu = p.containerMenu;
                    for (var slot : menu.slots) {
                        if (slot.container == p.getInventory() && slot.getContainerSlot() < 36 && slot.index != source) {
                            slot.set(ItemStack.EMPTY);
                        }
                    }
                    p.getInventory().setItem(net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND,
                            spread ? ItemStack.EMPTY : new ItemStack(Items.DIRT, 3));
                    menu.getSlot(source).set(original.copy());
                    menu.setCarried(spread ? new ItemStack(Items.FLINT, 9) : ItemStack.EMPTY);
                    menu.broadcastChanges();
                    int[] out = new int[2];
                    int n = 0;
                    for (var slot : menu.slots) {
                        if (n < 2 && slot.container == p.getInventory() && slot.getContainerSlot() >= 9
                                && slot.getContainerSlot() < 36 && slot.index != source) out[n++] = slot.index;
                    }
                    return out;
                });
                var before = totals();
                ItemStack offhandBefore = onServer(p -> p.getOffhandItem().copy());
                var status = onServer(p -> {
                    var menu = p.containerMenu;
                    var engine = new ShulkerEngine(owner -> owner == p, Log.LOG);
                    var token = engine.issue(p, new Message.SaStateRequest(1, menu.containerId, menu.getStateId(), source));
                    if (token.status() != ShulkerStatus.OK) throw new AssertionError("storage token " + token);
                    int digest = CursorDigest.of(menu.getCarried(), CursorDigest.server(p));
                    boolean notification = fault == ShulkerEngine.Fault.NOTIFICATION;
                    var listener = new ContainerListener() {
                        boolean observed;

                        @Override
                        public void slotChanged(AbstractContainerMenu changed, int slot, ItemStack stack) {
                            if (slot != source || observed) return;
                            observed = true;
                            throw new IllegalStateException("test listener failed after observing the commit");
                        }

                        @Override
                        public void dataChanged(AbstractContainerMenu changed, int id, int value) {}
                    };
                    if (notification) menu.addSlotListener(listener);
                    else ShulkerEngine.faultForDevelopment(fault);
                    try {
                        ShulkerDesk.Outcome outcome = spread
                                ? engine.spread(p, token.binding(), new Message.SaSpread(2, 1, menu.containerId,
                                        menu.getStateId(), digest, source, 0b11 << 20,
                                        List.of(Math.min(players[0], players[1]), Math.max(players[0], players[1]))))
                                : engine.apply(p, token.binding(), new Message.SaAction(2, 1, menu.containerId,
                                        menu.getStateId(), digest, ShulkerOp.SWAP_PLAYER, source, 4,
                                        net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND, ShulkerAmount.ALL));
                        if (notification && !listener.observed) throw new AssertionError("missing notification");
                        return outcome.status();
                    } finally {
                        if (notification) menu.removeSlotListener(listener);
                        ShulkerEngine.faultForDevelopment(ShulkerEngine.Fault.NONE);
                    }
                });
                boolean committed = fault == ShulkerEngine.Fault.NONE || fault == ShulkerEngine.Fault.NOTIFICATION;
                var expected = fault == ShulkerEngine.Fault.NOTIFICATION ? ShulkerStatus.FAULT
                        : committed ? ShulkerStatus.OK : ShulkerStatus.UNAVAILABLE;
                ItemStack offhandAfter = onServer(p -> p.getOffhandItem().copy());
                boolean offhandRight = spread ? offhandAfter.isEmpty()
                        : ItemStack.matches(offhandBefore, offhandAfter) != committed;
                record("storage SA3.5 " + kind + " " + fault, sameTotals(before, totals()) && status == expected
                        && ItemStack.matches(original, serverSlot(source)) != committed && offhandRight
                        && boxComponentsKept(original, serverSlot(source)), "physical totals, source and offhand, "
                                + status);
            }
        }
        onServer(p -> {
            p.getInventory().setItem(net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND, ItemStack.EMPTY);
            p.containerMenu.setCarried(ItemStack.EMPTY);
            p.containerMenu.getSlot(source).set(original.copy());
            p.containerMenu.broadcastChanges();
            return true;
        });
    }

    public void run() {
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            server = world.getServer();
            TestEra.waitForChunks(world);
            cmd("gamemode survival @a");
            cmd("tp @a 0.5 100 0.5 0 0");
            cmd("setblock 0 99 0 stone");
            // SA3.1: the floating panel is opt-in; this scenario still qualifies it.
            ctx.runOnClient(m -> {
                var core = unified.qol.QolUnifiedClient.core();
                var choice = core.choices().get("shulker_access");
                core.saveAndApply(java.util.Map.of("shulker_access",
                        choice.withSettings(choice.settings().with("panel", true))));
            });
            negotiation();
            BlockPos chest = place("chest", 0);
            fill(chest);
            open(chest);
            resize(1920, 1080, 3);
            inspectStorage();
            panelOperations();
            nesting();
            quickAccess();
            escapeAndSearch();
            pendingAndUnknown();
            stale();
            snapshotChecks();
            duplicateAndReusedIds(chest);
            popover(chest);
            otherParents();
            faults(chest);
            ctx.runOnClient(m -> m.player.closeContainer());
        } finally {
            ShulkerEngine.faultForDevelopment(ShulkerEngine.Fault.NONE);
            server = null;
            ctx.getInput().releaseAlt();
            ctx.getInput().releaseShift();
        }
        if (failures > 0) {
            throw new AssertionError("SA2 Fabric " + mc + ": " + failures + " failed checks");
        }
    }

    // ---------------------------------------------------------------- helpers

    void record(String id, boolean ok, String detail) {
        String line = "SA2 " + mc + " " + id + " " + (ok ? "PASS" : "FAIL") + " " + detail;
        evidence.add(line);
        Log.info(line);
        if (!ok) {
            failures++;
        }
    }

    void cmd(String command) {
        server.runOnServer(s -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), command));
    }

    static ServerPlayer player(MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }

    <T> T onServer(Function<ServerPlayer, T> f) {
        return server.computeOnServer(s -> f.apply(player(s)));
    }

    BlockPos place(String block, int x) {
        cmd("setblock " + x + " 100 3 " + block);
        return new BlockPos(x, 100, 3);
    }

    /** The SA1 rich box (every kind of component) in container slot 0, a stack of dirt in slot 1. */
    void fill(BlockPos pos) {
        String at = pos.getX() + " " + pos.getY() + " " + pos.getZ();
        cmd("item replace block " + at + " container.0 with " + Sa1FabricScenario.RICH_BOX);
        cmd("item replace block " + at + " container.1 with minecraft:dirt 5");
    }

    void open(BlockPos pos) {
        server.runOnServer(s -> {
            ServerPlayer p = player(s);
            MenuProvider provider = p.level().getBlockState(pos).getMenuProvider(p.level(), pos);
            p.openMenu(provider);
        });
        ctx.waitFor(m -> ClientEra.screen(m) instanceof AbstractContainerScreen<?> c
                && c.getMenu() == m.player.containerMenu && c.getMenu().containerId != 0);
        ctx.waitTicks(3);
    }

    void resize(int w, int h, int scale) {
        ctx.getInput().resizeWindow(w, h);
        ctx.runOnClient(m -> {
            m.options.guiScale().set(scale);
            m.resizeGui();
        });
        away();
        ctx.waitTicks(3);
    }

    void away() {
        ctx.getInput().setCursorPos(2, 2);
    }

    /** Window pixel of the centre of menu slot {@code index}. */
    int[] slotPixel(int index) {
        return ctx.computeOnClient(m -> {
            var screen = (AbstractContainerScreen<?>) ClientEra.screen(m);
            var acc = (ContainerScreenLayoutAccessor) screen;
            var slot = screen.getMenu().getSlot(index);
            double scale = m.getWindow().getGuiScale();
            return new int[] {(int) ((acc.qolUnified$layoutLeft() + slot.x + 8) * scale),
                    (int) ((acc.qolUnified$layoutTop() + slot.y + 8) * scale)};
        });
    }

    /** Window pixel of the centre of panel inner slot {@code inner}. */
    int[] innerPixel(int inner) {
        return ctx.computeOnClient(m -> {
            int[] r = ShulkerAccessHooks.panelRectForDevelopment();
            double scale = m.getWindow().getGuiScale();
            int x = r[0] + 7 + (inner % 9) * 18 + 9;
            int y = r[1] + 7 + 11 + (inner / 9) * 18 + 9;
            return new int[] {(int) (x * scale), (int) (y * scale)};
        });
    }

    /** A physical click (press and release) at a window pixel; then waits until Shulker Access is idle. */
    void click(int[] at, int button) {
        ctx.getInput().setCursorPos(at[0], at[1]);
        ctx.waitTicks(1);
        ctx.getInput().pressMouse(button);
        idle();
    }

    // TestInput.pressMouse omits GLFW modifiers. Vanilla reads the event's Shift bit.
    void shiftClick(int slot) {
        int[] at = slotPixel(slot);
        ctx.getInput().setCursorPos(at[0], at[1]);
        ctx.waitTicks(1);
        for (int action : new int[] {InputConstants.PRESS, InputConstants.RELEASE}) {
            ctx.runOnClient(mc -> unified.test.era.TestEra.mouse(mc, LEFT, unified.test.era.TestEra.SHIFT,
                    action));
            ctx.waitTicks(1);
        }
        idle();
    }

    void idle() {
        ctx.waitTicks(2);
        ctx.waitFor(m -> !ShulkerAccessClient.busy(), 200);
        ctx.waitTicks(3);
    }

    String panel() {
        return ctx.computeOnClient(m -> ShulkerAccessHooks.panelPlacementForDevelopment());
    }

    ItemStack serverSlot(int index) {
        return onServer(p -> p.containerMenu.getSlot(index).getItem().copy());
    }

    ItemStack serverCursor() {
        return onServer(p -> p.containerMenu.getCarried().copy());
    }

    static List<ItemStack> contents(ItemStack box) {
        NonNullList<ItemStack> list = NonNullList.withSize(27, ItemStack.EMPTY);
        box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(list);
        return list;
    }

    ItemStack inner(int boxSlot, int inner) {
        return contents(serverSlot(boxSlot)).get(inner);
    }

    static boolean isBox(ItemStack s) {
        return s.getItem() instanceof BlockItem b && b.getBlock() instanceof ShulkerBoxBlock;
    }

    /** Everything in the open menu, inside its boxes and on the cursor, grouped by item and full components. */
    List<ItemStack> totals() {
        return onServer(Sa2FabricScenario::totals);
    }

    static List<ItemStack> totals(ServerPlayer p) {
        List<ItemStack> kinds = new ArrayList<>();
        List<ItemStack> all = new ArrayList<>();
        for (var slot : p.containerMenu.slots) {
            all.add(slot.getItem());
            if (isBox(slot.getItem())) {
                all.addAll(contents(slot.getItem()));
            }
        }
        all.add(p.containerMenu.getCarried());
        // SA3.5: a chest menu has no offhand slot; the offhand swap must still conserve.
        if (p.containerMenu != p.inventoryMenu) all.add(p.getOffhandItem());
        for (ItemStack s : all) {
            if (s.isEmpty()) {
                continue;
            }
            ItemStack box = isBox(s) ? s.copy() : s;
            if (isBox(box)) {
                box.set(DataComponents.CONTAINER, ItemContainerContents.EMPTY); // contents counted separately
            }
            ItemStack kind = null;
            for (ItemStack k : kinds) {
                if (ItemStack.isSameItemSameComponents(k, box)) {
                    kind = k;
                }
            }
            if (kind == null) {
                kinds.add(box.copyWithCount(s.getCount()));
            } else {
                kind.grow(s.getCount());
            }
        }
        return kinds;
    }

    static boolean sameTotals(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (ItemStack x : a) {
            if (b.stream().noneMatch(y -> ItemStack.matches(x, y))) {
                return false;
            }
        }
        return true;
    }

    /** The box's components other than its contents are unchanged. */
    static boolean boxComponentsKept(ItemStack before, ItemStack after) {
        ItemStack a = before.copy();
        ItemStack b = after.copy();
        a.set(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        b.set(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        return ItemStack.matches(a, b);
    }

    /**
     * The client shows the server's stacks for these menu slots and the cursor. Compared as each side would store them:
     * on 1.21.11 the two sides hold their own registry entries (enchantments, trims), which never equal each other.
     */
    boolean synced(int... slots) {
        ctx.waitTicks(2);
        for (int s : slots) {
            if (!same("slot " + s, p -> p.containerMenu.getSlot(s).getItem())) {
                return false;
            }
        }
        return same("cursor", p -> p.containerMenu.getCarried());
    }

    private boolean same(String what, java.util.function.Function<net.minecraft.world.entity.player.Player, ItemStack> stack) {
        String onServer = onServer(p -> stored(p, stack.apply(p)));
        String onClient = ctx.computeOnClient(m -> stored(m.player, stack.apply(m.player)));
        if (!onServer.equals(onClient)) {
            Log.info("SA2 " + mc + " " + what + " differs, client: " + onClient + " server: " + onServer);
        }
        return onServer.equals(onClient);
    }

    /** The stack with every component, as a world would save it. */
    private static String stored(net.minecraft.world.entity.player.Player owner, ItemStack stack) {
        return ItemStack.OPTIONAL_CODEC.encodeStart(
                owner.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), stack).getOrThrow().toString();
    }

    ShulkerAccessClient.Last last() {
        return ctx.computeOnClient(m -> ShulkerAccessClient.lastForDevelopment());
    }

    String outcome() {
        return ctx.computeOnClient(m -> ShulkerAccessClient.lastForDevelopment() + "/"
                + ShulkerAccessClient.lastStatusForDevelopment() + "/" + ShulkerAccessClient.lastDetailForDevelopment());
    }

    void shot(String name) {
        ctx.waitTicks(3);
        Path file = ctx.takeScreenshot("sa2-" + mc + "-" + name);
        record("U " + name, true, "panel " + panel() + " -> " + file.getFileName());
    }

    // ---------------------------------------------------------------- N. negotiation

    void negotiation() {
        ctx.waitFor(m -> CompanionClient.shulkerAccess(), 400);
        boolean granted = ctx.computeOnClient(m -> ShulkerAccessClient.available());
        record("N1 owner-granted", granted, "the integrated host granted unified:shulker_access to its owner");
    }

    // ---------------------------------------------------------------- P. panel operations (physical input)

    private long matchingUnits() {
        return ctx.computeOnClient(m -> ((InventorySearchHolder) ClientEra.screen(m)).qolUnified$searchSession()
                .matches().totals().units());
    }

    void panelOperations() {
        var field = ctx.computeOnClient(m -> ((InventorySearchHolder) ClientEra.screen(m)).qolUnified$searchSession().fieldWidget());
        double scale = ctx.computeOnClient(m -> m.getWindow().getGuiScale());
        click(new int[] {(int) ((field.getX() + 7) * scale), (int) ((field.getY() + 6) * scale)}, LEFT);
        ctx.getInput().typeChars("cobblestone");
        ctx.waitTicks(3);
        long original = matchingUnits();
        ItemStack box0 = serverSlot(0);
        List<ItemStack> before = totals();
        click(slotPixel(0), MIDDLE);
        String placed = panel();
        record("P1 middle-click-opens", "RIGHT".equals(placed), "middle-click on the box opened the panel: " + placed);
        record("US2.3 single source", original == 64 && matchingUnits() == original, "panel keeps one nested stack");
        boolean token = ctx.computeOnClient(m -> ShulkerAccessClient.hasTokenForDevelopment(0));
        record("P2 token-prefetched", token, "opening the panel fetched a token for the observed state");
        shot("chest-1920x1080-gui3-right");
        ItemStack dirt = serverSlot(1);
        ctx.getInput().holdShift();
        shiftClick(1);
        int moved = onServer(player -> {
            for (int i = 27; i < player.containerMenu.slots.size(); i++) {
                if (ItemStack.matches(player.containerMenu.getSlot(i).getItem(), dirt)) return i;
            }
            return -1;
        });
        record("Q0 vanilla shift", moved >= 0 && serverSlot(1).isEmpty() && ItemStack.matches(box0, serverSlot(0))
                && sameTotals(before, totals()), "ordinary parent Shift-click targets player inventory");
        if (moved >= 0) shiftClick(moved);
        record("Q0b vanilla return", serverCursor().isEmpty() && ItemStack.matches(serverSlot(1), dirt)
                && sameTotals(before, totals()), "vanilla quick move back preserves the cursor and items");
        ctx.getInput().releaseShift();
        ItemStack sword = inner(0, 0).copy();

        click(innerPixel(4), LEFT);
        record("E1 extract-all", serverCursor().is(Items.COBBLESTONE) && serverCursor().getCount() == 64
                && inner(0, 4).isEmpty() && last() == ShulkerAccessClient.Last.OK,
                "left-click took 64 cobblestone to the cursor; " + outcome());
        ctx.waitTicks(2);
        record("US2.3 cursor excluded", matchingUnits() == 0, "extraction removes units");
        record("E1b conserved-synced", sameTotals(before, totals()) && synced(0)
                && boxComponentsKept(box0, serverSlot(0)), "totals equal, client = server, box components kept");

        click(innerPixel(4), LEFT);
        record("I1 insert-all", serverCursor().isEmpty() && inner(0, 4).getCount() == 64,
                "left-click put the cursor stack back; " + outcome());

        click(innerPixel(3), RIGHT);
        record("E2 extract-half", serverCursor().is(Items.STICK) && serverCursor().getCount() == 30
                && inner(0, 3).getCount() == 30, "right-click took half of 60 sticks (max stack 99): "
                + serverCursor().getCount());

        click(innerPixel(10), RIGHT);
        record("I2 insert-one", inner(0, 10).getCount() == 1 && serverCursor().getCount() == 29,
                "right-click on an empty slot placed one stick");

        click(innerPixel(0), LEFT);
        record("S1 swap", ItemStack.matches(serverCursor(), sword) && inner(0, 0).is(Items.STICK),
                "left-click on the sword with sticks swapped them; the sword kept every component");
        click(innerPixel(0), LEFT);
        record("S2 swap-back", serverCursor().is(Items.STICK) && ItemStack.matches(inner(0, 0), sword),
                "swapped back");
        click(innerPixel(3), LEFT);
        record("I3 merge", serverCursor().isEmpty() && inner(0, 3).getCount() == 59,
                "29 sticks merged into 30, up to the 99 limit");

        // SA5: the number key over a panel cell swaps it, as over a tab's cell; the drop key does nothing.
        ItemStack cobble = inner(0, 4).copy();
        int[] four = innerPixel(4);
        ctx.getInput().setCursorPos(four[0], four[1]);
        ctx.waitTicks(2);
        ctx.getInput().pressKey(o -> o.keyHotbarSlots[8]);
        idle();
        boolean out = inner(0, 4).isEmpty() && onServer(p -> ItemStack.matches(p.getInventory().getItem(8), cobble));
        ctx.getInput().pressKey(o -> o.keyHotbarSlots[8]);
        idle();
        boolean in = ItemStack.matches(inner(0, 4), cobble) && onServer(p -> p.getInventory().getItem(8).isEmpty());
        ctx.getInput().pressKey(o -> o.keyDrop);
        idle();
        record("K0 panel-keys", out && in && ItemStack.matches(inner(0, 4), cobble) && sameTotals(before, totals()),
                "number key swapped the cell with the hotbar and back; the drop key changed nothing; " + outcome());

        ItemStack rockets = inner(0, 26).copy();
        ctx.getInput().holdShift();
        click(innerPixel(26), LEFT);
        ctx.getInput().releaseShift();
        int landed = onServer(p -> {
            for (int i = 27; i < p.containerMenu.slots.size(); i++) {
                if (ItemStack.matches(p.containerMenu.getSlot(i).getItem(), rockets)) {
                    return i;
                }
            }
            return -1;
        });
        String where = onServer(p -> {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < p.containerMenu.slots.size(); i++) {
                if (p.containerMenu.getSlot(i).hasItem()) {
                    b.append(i).append('=').append(p.containerMenu.getSlot(i).getItem()).append(' ');
                }
            }
            return b + "cursor=" + p.containerMenu.getCarried() + " inner26=" + contents(p.containerMenu.getSlot(0)
                    .getItem()).get(26);
        });
        record("Q1 quick-move-out", landed >= 0 && inner(0, 26).isEmpty(),
                "Shift + click moved the fireworks to player slot " + landed + "; " + outcome() + "; " + where);
        if (landed < 0) {
            return;
        }

        ctx.getInput().holdShift();
        ctx.getInput().holdAlt();
        click(slotPixel(landed), LEFT);
        ctx.getInput().releaseAlt();
        ctx.getInput().releaseShift();
        boolean inBox = contents(serverSlot(0)).stream().anyMatch(s -> ItemStack.matches(s, rockets));
        record("Q2 quick-move-in", inBox && serverSlot(landed).isEmpty(),
                "Alt + Shift + click on the parent slot moved the fireworks back into the box; " + outcome());
        record("P3 conserved-after-all", sameTotals(before, totals()) && synced(0, landed)
                && boxComponentsKept(box0, serverSlot(0)), "every item and component is conserved");
    }

    // ---------------------------------------------------------------- N. nesting

    void nesting() {
        cmd("item replace entity @p inventory.0 with " + BLUE_BOX);
        ctx.waitTicks(3);
        List<ItemStack> before = totals();
        ItemStack box0 = serverSlot(0);
        click(slotPixel(27), LEFT); // vanilla pickup of the second box
        record("N2 picked-box", isBox(serverCursor()), "vanilla click picked up " + serverCursor());
        click(innerPixel(15), LEFT);
        ShulkerAccessClient.Last l = last();
        ctx.runOnClient(m -> ShulkerAccessClient.resetForDevelopment());
        record("N3 no-nesting-panel", isBox(serverCursor()) && ItemStack.matches(box0, serverSlot(0))
                && l == ShulkerAccessClient.Last.REFUSED,
                "the panel refused a box inside a box; " + outcome());
        ctx.getInput().holdAlt();
        click(slotPixel(0), RIGHT);
        ctx.getInput().releaseAlt();
        record("N4 no-nesting-quick", isBox(serverCursor()) && ItemStack.matches(box0, serverSlot(0))
                && last() == ShulkerAccessClient.Last.REFUSED,
                "Alt + right-click refused it too; " + outcome());
        record("N5 nesting-conserved", sameTotals(before, totals()), "nothing changed");
        click(slotPixel(27), LEFT);
        cmd("item replace entity @p inventory.0 with minecraft:air");
        ctx.waitTicks(3);
    }

    // ---------------------------------------------------------------- A. quick access (Alt)

    void quickAccess() {
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE); // close the panel first
        ctx.waitTicks(3);
        ItemStack box0 = serverSlot(0);
        int[] at = slotPixel(0);
        ctx.getInput().setCursorPos(at[0], at[1]);
        ctx.waitTicks(2);
        ctx.getInput().holdAlt();
        ctx.getInput().scroll(-1);
        ctx.getInput().scroll(-1);
        ctx.waitTicks(3);
        int selected = ctx.computeOnClient(m -> ShulkerSelection.of(
                m.player.containerMenu.getSlot(0).getItem()));
        record("A1 alt-wheel-selects", selected == 2 && ItemStack.matches(box0, serverSlot(0)),
                "Alt + wheel selected inner slot " + selected + "; Mouse Tweaks did not move the box");
        if (selected < 0) {
            ctx.getInput().releaseAlt();
            return;
        }
        shot("chest-quick-selection");
        ctx.runOnClient(m -> {
            var core = unified.qol.QolUnifiedClient.core();
            core.saveAndApply(java.util.Map.of("shulker_preview",
                    core.choices().get("shulker_preview").withEnabled(false)));
        });
        ctx.getInput().scroll(1);
        ctx.waitTicks(3);
        ctx.getInput().scroll(-1);
        ctx.waitTicks(4);
        record("A1b standalone", ctx.computeOnClient(m -> ShulkerSelection.visible(
                m.player.containerMenu.getSlot(0).getItem(), selected)
                && unified.qol.feature.shulkerpreview.ShulkerPreviewFeature.activeSettings() == null),
                "selected stack indicated with preview off");
        shot("chest-standalone-selection");
        ItemStack expected = inner(0, selected).copy();
        ctx.getInput().pressMouse(LEFT);
        idle();
        record("A2 alt-left-extracts", ItemStack.matches(serverCursor(), expected) && inner(0, selected).isEmpty(),
                "Alt + left-click took the selection; " + outcome());
        ctx.getInput().pressMouse(RIGHT);
        idle();
        ctx.getInput().releaseAlt();
        ctx.runOnClient(m -> {
            var core = unified.qol.QolUnifiedClient.core();
            core.saveAndApply(java.util.Map.of("shulker_preview",
                    core.choices().get("shulker_preview").withEnabled(true)));
        });
        boolean back = contents(serverSlot(0)).stream().anyMatch(s -> ItemStack.matches(s, expected));
        record("A3 alt-right-inserts", serverCursor().isEmpty() && back && boxComponentsKept(box0, serverSlot(0)),
                "Alt + right-click put the cursor stack into the first fitting slot; " + outcome());
        ItemStack dirt = serverSlot(1);
        int[] dirtAt = slotPixel(1);
        ctx.getInput().setCursorPos(dirtAt[0], dirtAt[1]);
        ctx.waitTicks(2);
        ctx.getInput().scroll(-1);
        ctx.waitTicks(4);
        record("A4 plain-wheel-untouched", !ItemStack.matches(dirt, serverSlot(1)),
                "without Alt the wheel still reaches Mouse Tweaks (it moved the dirt): no binding overridden");
        // Put the chest back as it was for the next steps.
        cmd("item replace block 0 100 3 container.1 with minecraft:dirt 5");
        cmd("clear @p minecraft:dirt");
        ctx.waitTicks(3);
        away();
    }

    // ---------------------------------------------------------------- K. Escape and Inventory Search

    void escapeAndSearch() {
        click(slotPixel(0), MIDDLE);
        GuiRect panel = rect();
        boolean clear = ctx.computeOnClient(m -> {
            var screen = (AbstractContainerScreen<?>) ClientEra.screen(m);
            var snap = InventoryLayouts.snapshot(screen, PROBE);
            for (GuiAllocation a : snap.layout().allocations()) {
                if (a.rect() != null && a.rect().intersects(panel)) {
                    return false;
                }
            }
            return true;
        });
        boolean search = ctx.computeOnClient(m -> ClientEra.screen(m).children().stream()
                .anyMatch(c -> c instanceof EditBox));
        record("K1 search-not-covered", panel != null && clear && search,
                "the side panel avoids every coordinator row; the Inventory Search field is still there");
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitTicks(3);
        boolean parentOpen = ctx.computeOnClient(m -> ClientEra.screen(m) instanceof AbstractContainerScreen<?>);
        record("K2 escape-closes-panel-first", panel() == null && parentOpen,
                "Escape closed the panel; the chest stayed open");
        var field = ctx.computeOnClient(m -> ((InventorySearchHolder) ClientEra.screen(m)).qolUnified$searchSession().fieldWidget());
        double scale = ctx.computeOnClient(m -> m.getWindow().getGuiScale());
        click(new int[] {(int) ((field.getX() + field.getWidth() - 8) * scale), (int) ((field.getY() + 6) * scale)}, LEFT);
        for (int i = 0; i < "cobblestone".length(); i++) ctx.getInput().pressKey(InputConstants.getKey("key.keyboard.backspace"));
        ctx.getInput().pressKey(InputConstants.getKey("key.keyboard.enter"));
    }

    GuiRect rect() {
        int[] r = ctx.computeOnClient(m -> ShulkerAccessHooks.panelRectForDevelopment());
        return r == null ? null : new GuiRect(r[0], r[1], r[2], r[3]);
    }

    static final InventoryLayouts.Provider PROBE = new InventoryLayouts.Provider() {
        @Override
        public GuiContribution contribution(AbstractContainerScreen<?> screen) {
            return null;
        }

        @Override
        public void layoutChanged(AbstractContainerScreen<?> screen) {
        }
    };

    // ---------------------------------------------------------------- U. pending, unknown, late result

    void pendingAndUnknown() {
        click(slotPixel(0), MIDDLE);
        List<ItemStack> before = totals();
        long sent = ctx.computeOnClient(m -> ShulkerAccessClient.sentActionsForDevelopment());
        server.runOnServer(s -> IntegratedHost.holdShulkerResultsForDevelopment(true));
        int[] at = innerPixel(4);
        ctx.getInput().setCursorPos(at[0], at[1]);
        ctx.waitTicks(1);
        ctx.getInput().pressMouse(LEFT);
        ctx.waitTicks(4);
        boolean busy = ctx.computeOnClient(m -> ShulkerAccessClient.busy());
        ItemStack dirt = serverSlot(1);
        click(slotPixel(1), LEFT); // a vanilla click while the request is in flight
        record("U1 one-outstanding", busy && ItemStack.matches(dirt, serverSlot(1)),
                "while the result was outstanding the vanilla click on the dirt was held back");
        ctx.waitFor(m -> ShulkerAccessClient.lastForDevelopment() == ShulkerAccessClient.Last.UNKNOWN, 200);
        long after = ctx.computeOnClient(m -> ShulkerAccessClient.sentActionsForDevelopment());
        record("U2 unknown-not-retried", last() == ShulkerAccessClient.Last.UNKNOWN && after == sent + 1,
                "no result in 5 s: outcome unknown, sent once, never retried (" + (after - sent) + " sent)");
        record("U3 view-is-server", synced(0, 1) && sameTotals(before, totals()),
                "the client shows the server's state (the write happened; the cursor holds it)");
        int late = server.computeOnServer(s -> {
            IntegratedHost.holdShulkerResultsForDevelopment(false);
            return IntegratedHost.releaseShulkerResultsForDevelopment();
        });
        ctx.waitTicks(5);
        long afterLate = ctx.computeOnClient(m -> ShulkerAccessClient.sentActionsForDevelopment());
        record("U4 late-result-ignored", late == 1 && last() == ShulkerAccessClient.Last.UNKNOWN
                && afterLate == after, "the late result arrived and changed nothing; nothing was replayed");
        click(innerPixel(4), LEFT); // put the cobblestone back (a fresh token is fetched first)
        record("U5 recovers", serverCursor().isEmpty() && inner(0, 4).getCount() == 64,
                "the next gesture fetched a fresh token and worked; " + outcome());
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitTicks(2);
    }

    // ---------------------------------------------------------------- T. stale observations

    void stale() {
        ctx.runOnClient(m -> ShulkerAccessClient.resetForDevelopment());
        ShulkerAccessClient.Intent slots = ctx.computeOnClient(m -> ShulkerAccessClient.observe(0,
                ShulkerOp.EXTRACT, 4, 0, ShulkerAmount.ALL));
        cmd("item replace block 0 100 3 container.2 with minecraft:gravel 3"); // advances the state id
        ctx.waitTicks(4);
        ctx.runOnClient(m -> ShulkerAccessClient.act(slots));
        idle();
        record("T1 stale-slots", ctx.computeOnClient(m -> ShulkerAccessClient.lastStatusForDevelopment())
                == ShulkerStatus.STALE && inner(0, 4).getCount() == 64,
                "an action observed before a vanilla slot change was refused, nothing written; " + outcome());
        ShulkerAccessClient.Intent cursor = ctx.computeOnClient(m -> ShulkerAccessClient.observe(0,
                ShulkerOp.EXTRACT, 4, 0, ShulkerAmount.ALL));
        server.runOnServer(s -> {
            ServerPlayer p = player(s);
            p.containerMenu.setCarried(new ItemStack(Items.FLINT, 2)); // the cursor sync carries no state id
            p.containerMenu.broadcastChanges();
        });
        ctx.waitTicks(4);
        int[] ids = onServer(p -> new int[] {p.containerMenu.getStateId()});
        ctx.runOnClient(m -> ShulkerAccessClient.act(cursor));
        idle();
        record("T2 stale-cursor", ctx.computeOnClient(m -> ShulkerAccessClient.lastStatusForDevelopment())
                == ShulkerStatus.STALE && serverCursor().is(Items.FLINT) && inner(0, 4).getCount() == 64,
                "same state id " + ids[0] + ", different cursor: refused by the cursor binding; " + outcome());
        server.runOnServer(s -> {
            player(s).containerMenu.setCarried(ItemStack.EMPTY);
            player(s).containerMenu.broadcastChanges();
        });
        cmd("item replace block 0 100 3 container.2 with minecraft:air");
        ctx.waitTicks(4);
    }

    /** Direct backend probes in the disposable integrated world, independent of the client cache. */
    void snapshotChecks() {
        List<ItemStack> before = totals();
        boolean[] checks = onServer(player -> {
            var engine = new ShulkerEngine(p -> p == player, Log.LOG);
            var menu = player.containerMenu;
            var source = menu.getSlot(0);
            ItemStack original = source.getItem().copy();
            var request = new Message.SaStateRequest(1, menu.containerId, menu.getStateId(), 0);
            var issued = engine.issue(player, request);
            if (issued.status() != ShulkerStatus.OK) throw new AssertionError("fixture token");
            source.set(original.copy());
            for (int i = 0; i < 32768; i++) menu.incrementStateId();
            if (menu.getStateId() != request.stateId()) throw new AssertionError("counter did not wrap");
            var extract = new Message.SaAction(2, 1, menu.containerId, menu.getStateId(), 0,
                    ShulkerOp.EXTRACT, 0, 4, 0, ShulkerAmount.ALL);
            boolean identity = engine.apply(player, issued.binding(), extract).status() == ShulkerStatus.STALE
                    && menu.getCarried().isEmpty() && ItemStack.matches(original, source.getItem());
            var next = engine.issue(player, request);
            if (next.status() != ShulkerStatus.OK) throw new AssertionError("replacement token");
            ItemStack cursor = new ItemStack(Items.FLINT);
            menu.setCarried(cursor.copy());
            try {
                // Even an action with the exact current digest cannot override the bound empty cursor.
                var swap = new Message.SaAction(3, 1, menu.containerId, menu.getStateId(),
                        CursorDigest.of(cursor, CursorDigest.server(player)), ShulkerOp.SWAP, 0, 4, 0, ShulkerAmount.ALL);
                boolean unchanged = engine.apply(player, next.binding(), swap).status() == ShulkerStatus.STALE
                        && ItemStack.matches(cursor, menu.getCarried()) && ItemStack.matches(original, source.getItem());
                return new boolean[] {identity, unchanged};
            } finally {
                menu.setCarried(ItemStack.EMPTY);
                menu.broadcastChanges();
                // Before 1.21.2 a cursor the server changed advances the menu's counter, and the client ignores the new
                // number. Without the full state the next request would be refused STALE, and R1 would test nothing.
                menu.sendAllDataToRemote();
            }
        });
        ctx.waitTicks(3);
        record("T3 source identity", checks[0] && sameTotals(before, totals()), "equal replacement invalidated token");
        record("T4 semantic cursor", checks[1] && synced(0), "matching digest cannot override bound cursor");
    }

    // ---------------------------------------------------------------- R. duplicates and reused menu ids

    void duplicateAndReusedIds(BlockPos chest) {
        int[] state = ctx.computeOnClient(m -> new int[] {m.player.containerMenu.containerId,
                m.player.containerMenu.getStateId()});
        int id1 = ctx.computeOnClient(m -> ShulkerAccessClient.nextRequestIdForDevelopment());
        ctx.runOnClient(m -> CompanionClient.shulker(new Message.SaStateRequest(id1, state[0], state[1], 0)));
        ctx.waitTicks(4);
        Message got = ctx.computeOnClient(m -> ShulkerAccessClient.lastMessageForDevelopment());
        long token = got instanceof Message.SaState s && s.status() == ShulkerStatus.OK ? s.token() : 0;
        int id2 = ctx.computeOnClient(m -> ShulkerAccessClient.nextRequestIdForDevelopment());
        int digest = ctx.computeOnClient(m -> EraDigest.of(m.player.containerMenu.getCarried(),
                m.getConnection()));
        Message.SaAction action = new Message.SaAction(id2, token == 0 ? 1 : token, state[0], state[1], digest,
                ShulkerOp.EXTRACT, 0, 4, 0, ShulkerAmount.ALL);
        ctx.runOnClient(m -> CompanionClient.shulker(action));
        ctx.waitTicks(4);
        Message first = ctx.computeOnClient(m -> ShulkerAccessClient.lastMessageForDevelopment());
        ctx.runOnClient(m -> CompanionClient.shulker(action));
        ctx.waitTicks(4);
        Message second = ctx.computeOnClient(m -> ShulkerAccessClient.lastMessageForDevelopment());
        record("R1 duplicate-not-reapplied", token != 0 && first instanceof Message.SaResult r
                && r.status() == ShulkerStatus.OK && first.equals(second) && serverCursor().getCount() == 64
                && inner(0, 4).isEmpty(), "the same request twice: one write, the remembered answer twice; token "
                        + token + ", first " + first + ", second " + second + ", cursor " + serverCursor() + ", inner " + inner(0, 4));
        long fresh = first instanceof Message.SaResult r ? r.token() : 0;
        // Put the cobblestone back through the panel (gesture path).
        click(slotPixel(0), MIDDLE);
        click(innerPixel(4), LEFT);
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitTicks(2);
        // Reopen the chest until vanilla's container id comes round again (it counts 1-100).
        int oldId = ctx.computeOnClient(m -> m.player.containerMenu.containerId);
        for (int i = 0; i < 100; i++) {
            server.runOnServer(s -> {
                ServerPlayer p = player(s);
                p.openMenu(p.level().getBlockState(chest).getMenuProvider(p.level(), chest));
            });
            if (i % 10 == 9) {
                ctx.waitTicks(1);
            }
        }
        ctx.waitFor(m -> m.player.containerMenu.containerId == oldId
                && ClientEra.screen(m) instanceof AbstractContainerScreen<?> c && c.getMenu() == m.player.containerMenu);
        ctx.waitTicks(3);
        int[] now = ctx.computeOnClient(m -> new int[] {m.player.containerMenu.containerId,
                m.player.containerMenu.getStateId()});
        int id3 = ctx.computeOnClient(m -> ShulkerAccessClient.nextRequestIdForDevelopment());
        int digest2 = ctx.computeOnClient(m -> EraDigest.of(m.player.containerMenu.getCarried(),
                m.getConnection()));
        ctx.runOnClient(m -> CompanionClient.shulker(new Message.SaAction(id3, fresh == 0 ? 1 : fresh, now[0],
                now[1], digest2, ShulkerOp.EXTRACT, 0, 4, 0, ShulkerAmount.ALL)));
        ctx.waitTicks(4);
        Message reused = ctx.computeOnClient(m -> ShulkerAccessClient.lastMessageForDevelopment());
        record("R2 reused-container-id", now[0] == oldId && reused instanceof Message.SaResult r2
                && r2.status() == ShulkerStatus.STALE && inner(0, 4).getCount() == 64,
                "container id " + oldId + " came round again; the old menu's token was refused: " + reused);
    }

    // ---------------------------------------------------------------- O. small window: popover

    void popover(BlockPos chest) {
        resize(854, 480, 0);
        click(slotPixel(0), MIDDLE);
        String placed = panel();
        record("O1 popover-when-nothing-fits", "POPOVER".equals(placed), "854×480, automatic scale: " + placed);
        shot("chest-854x480-guiauto-popover");
        // A point inside the popover's title strip that lies over a parent slot: the parent must not see the click.
        int covered = ctx.computeOnClient(m -> {
            var screen = (AbstractContainerScreen<?>) ClientEra.screen(m);
            var acc = (ContainerScreenLayoutAccessor) screen;
            int[] r = ShulkerAccessHooks.panelRectForDevelopment();
            for (var slot : screen.getMenu().slots) {
                int x = acc.qolUnified$layoutLeft() + slot.x + 8;
                int y = acc.qolUnified$layoutTop() + slot.y + 8;
                if (slot.hasItem() && x >= r[0] && x < r[0] + r[2] && y >= r[1] && y < r[1] + r[3]) {
                    return slot.index;
                }
            }
            return -1;
        });
        if (covered >= 0) {
            ItemStack under = serverSlot(covered);
            click(slotPixel(covered), LEFT);
            record("O2 popover-isolates-input", ItemStack.matches(under, serverSlot(covered))
                    && (serverCursor().isEmpty() || !ItemStack.matches(serverCursor(), under)),
                    "a click over covered parent slot " + covered + " went to the popover only");
            if (!serverCursor().isEmpty()) {
                click(slotPixel(covered), LEFT); // put back what the panel took, if anything
            }
            // SA5: vanilla's slot keys act on the slot under the pointer, which the popover covers here.
            int[] at = slotPixel(covered);
            var before = totals();
            ctx.getInput().setCursorPos(at[0], at[1]);
            ctx.waitTicks(2);
            ctx.getInput().pressKey(o -> o.keyHotbarSlots[7]);
            idle();
            ctx.getInput().pressKey(o -> o.keyDrop);
            idle();
            record("O3 popover-isolates-keys", ItemStack.matches(under, serverSlot(covered))
                    && sameTotals(before, totals()), "number and drop keys over covered parent slot " + covered
                    + ": before " + under + " now " + serverSlot(covered));
        } else {
            record("O2 popover-isolates-input", false, "no covered filled parent slot found to test");
        }
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        resize(1920, 1080, 3);
    }

    // ---------------------------------------------------------------- Q-SA2 parents

    void otherParents() {
        ctx.runOnClient(m -> m.player.closeContainer());
        ctx.waitTicks(3);
        // Player inventory: the box in the hotbar, opened with the inventory key.
        cmd("item replace entity @p hotbar.0 with " + Sa1FabricScenario.RICH_BOX);
        ctx.waitTicks(3);
        ctx.getInput().pressKey(m -> m.keyInventory);
        ctx.waitFor(m -> ClientEra.screen(m) instanceof InventoryScreen);
        ctx.waitTicks(3);
        parent("inventory", 36);
        ctx.runOnClient(m -> m.player.closeContainer());
        // Vanilla's close packet carries no menu the server checks: let it arrive before the server opens the next
        // menu, or it would close that one on the server only (SA2 finding: Shulker Access then answers STALE).
        ctx.waitTicks(5);
        cmd("item replace entity @p hotbar.0 with minecraft:air");
        BlockPos barrel = place("barrel", 4);
        fill(barrel);
        open(barrel);
        parent("barrel", 0);
        BlockPos trapped = place("trapped_chest", 5);
        fill(trapped);
        open(trapped);
        parent("trapped-chest", 0);
        cmd("item replace entity @p enderchest.0 with " + Sa1FabricScenario.RICH_BOX);
        openEnder();
        parent("ender-chest", 0);
        cmd("setblock -3 100 3 chest[facing=north,type=left]");
        cmd("setblock -2 100 3 chest[facing=north,type=right]");
        BlockPos dbl = new BlockPos(-2, 100, 3);
        fill(dbl);
        open(dbl);
        int rows = ctx.computeOnClient(m -> m.player.containerMenu instanceof ChestMenu c ? c.getRowCount() : 0);
        int box = onServer(p -> {
            for (var slot : p.containerMenu.slots) {
                if (isBox(slot.getItem())) {
                    return slot.index;
                }
            }
            return -1;
        });
        record("D0 double-chest", rows == 6 && box >= 0, "double chest: " + rows + " rows, box at " + box);
        parent("double-chest", box);
        ctx.runOnClient(m -> m.player.closeContainer());
        ctx.waitTicks(3);
    }

    /** BL-SA1: an installed Fabric game before 26.1 has Fabric's names for these fields (each number is one field). */
    private static final java.util.Map<String, List<String>> FIELD_NAMES = java.util.Map.of(
            "items", List.of("items", "field_7547", "field_5828", "field_11927", "field_16410"),
            "list", List.of("list", "field_11115"),
            "container1", List.of("container1", "field_5769"),
            "container2", List.of("container2", "field_5771"));

    private static Object field(Object owner, String name) {
        for (Class<?> type = owner.getClass(); type != null; type = type.getSuperclass()) {
            for (String candidate : FIELD_NAMES.getOrDefault(name, List.of(name))) {
                try {
                    var field = type.getDeclaredField(candidate);
                    field.setAccessible(true);
                    return field.get(owner);
                } catch (NoSuchFieldException absent) {
                    // Continue with the other names, then with the vanilla superclass.
                } catch (IllegalAccessException error) {
                    throw new AssertionError(error);
                }
            }
        }
        throw new AssertionError(name);
    }

    private static void inspect(Object owner) {
        if (owner instanceof net.minecraft.world.CompoundContainer) {
            inspect(field(owner, "container1"));
            inspect(field(owner, "container2"));
            return;
        }
        Object items = field(owner, "items");
        Log.info("SA3 backing " + owner.getClass() + " " + items.getClass() + " " + field(items, "list").getClass());
    }

    void inspectStorage() {
        onServer(p -> {
            inspect(p.getInventory());
            if (p.containerMenu instanceof ChestMenu chest) inspect(chest.getContainer());
            Log.info("SA3 slots " + p.containerMenu.slots.stream().map(s -> s.getClass().getName()).distinct().toList());
            return true;
        });
    }

    /** Extract and insert one stack in this parent through the panel, with physical clicks. */
    void parent(String name, int boxSlot) {
        inspectStorage();
        List<ItemStack> before = totals();
        ItemStack box = serverSlot(boxSlot);
        click(slotPixel(boxSlot), MIDDLE);
        String placed = panel();
        shot(name + "-1920x1080-gui3-" + (placed == null ? "none" : placed.toLowerCase()));
        String ids = "client state " + ctx.computeOnClient(m -> m.player.containerMenu.getStateId()) + ", server "
                + onServer(p -> p.containerMenu.getStateId());
        click(innerPixel(4), LEFT);
        boolean took = serverCursor().is(Items.COBBLESTONE) && inner(boxSlot, 4).isEmpty();
        ids += " -> " + outcome();
        click(innerPixel(4), LEFT);
        record("PA " + name, placed != null && took && serverCursor().isEmpty() && inner(boxSlot, 4).getCount() == 64
                && sameTotals(before, totals()) && boxComponentsKept(box, serverSlot(boxSlot)) && synced(boxSlot),
                "panel " + placed + ", extract and insert through physical clicks, conserved; " + ids + "; "
                + outcome());
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitTicks(2);
    }

    // ---------------------------------------------------------------- F. write faults (last: FAULT ends SA)

    void faults(BlockPos chest) {
        open(chest);
        click(slotPixel(0), MIDDLE);
        for (ShulkerEngine.Fault f : List.of(ShulkerEngine.Fault.BETWEEN_WRITES, ShulkerEngine.Fault.READ_BACK,
                ShulkerEngine.Fault.RESTORE_BEFORE, ShulkerEngine.Fault.RESTORE_AFTER)) {
            List<ItemStack> before = totals();
            ItemStack box = serverSlot(0);
            ShulkerEngine.faultForDevelopment(f);
            click(innerPixel(4), LEFT);
            ShulkerEngine.faultForDevelopment(ShulkerEngine.Fault.NONE);
            record("F " + f, ctx.computeOnClient(m -> ShulkerAccessClient.lastStatusForDevelopment())
                    == ShulkerStatus.UNAVAILABLE && ItemStack.matches(box, serverSlot(0)) && serverCursor().isEmpty()
                    && sameTotals(before, totals()) && synced(0),
                    "the write failed and was rolled back and proven: nothing changed; " + outcome());
        }
        List<ItemStack> before = totals();
        ShulkerEngine.faultForDevelopment(ShulkerEngine.Fault.ROLLBACK);
        click(innerPixel(4), LEFT);
        ShulkerEngine.faultForDevelopment(ShulkerEngine.Fault.NONE);
        boolean stopped = !ctx.computeOnClient(m -> ShulkerAccessClient.available());
        record("F ROLLBACK", last() == ShulkerAccessClient.Last.FAULT && stopped && synced(0)
                && sameTotals(before, totals()), "the restore could not be proven: FAULT, full resync, Shulker Access "
                + "stopped for the session; " + outcome());
        click(slotPixel(0), MIDDLE);
        record("F2 fault-falls-back", panel() == null, "after a fault the middle-click no longer opens the panel");
    }

    static final class Log {
        private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("unified_sa2");

        static void info(String line) {
            LOG.info(line);
        }
    }
}
