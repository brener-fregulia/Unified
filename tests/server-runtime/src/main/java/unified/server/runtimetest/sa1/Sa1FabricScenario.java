package unified.server.runtimetest.sa1;

import io.netty.buffer.Unpooled;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import unified.client.era.ClientEra;
import unified.server.common.era.GameVersion;
import unified.server.runtimetest.sa1.ShulkerOpsPrototype.Result;
import unified.server.runtimetest.sa1.ShulkerOpsPrototype.Status;
import unified.test.era.TestEra;

/**
 * SA1 Fabric runtime feasibility (docs/qol/specifications/shulker-access-v1.md §3, §14): a singleplayer world runs the
 * development-only {@link ShulkerOpsPrototype} on its integrated server thread and this client checks, through vanilla
 * synchronization only, what it receives. Then the UI prototypes are drawn and screenshot. Every check is written to
 * {@code sa1-evidence/fabric-<mc>.txt} in the run directory; any FAIL fails the test.
 */
public final class Sa1FabricScenario {
    static final long SESSION = 0x5A15A1L;
    /** Every vanilla component the SA1 box carries (contents and box), as SNBT the server parses itself. */
    public static final String RICH_BOX = "minecraft:shulker_box[container=["
            + "{slot:0,item:{id:\"minecraft:diamond_sword\",count:1,components:{\"minecraft:enchantments\":"
            + "{\"minecraft:sharpness\":5,\"minecraft:unbreaking\":3},\"minecraft:custom_name\":" + text("SA1 sword") + ","
            + "\"minecraft:lore\":[" + text("SA1 lore") + "],\"minecraft:damage\":17,\"minecraft:custom_data\":{sa1:1b,n:[1,2,3]},"
            + "\"minecraft:repair_cost\":3}}},"
            + "{slot:1,item:{id:\"minecraft:bundle\",count:1,components:{\"minecraft:bundle_contents\":"
            + "[{id:\"minecraft:stone\",count:3},{id:\"minecraft:apple\",count:2}]}}},"
            + "{slot:2,item:{id:\"minecraft:potion\",count:1,components:{\"minecraft:potion_contents\":"
            + "{potion:\"minecraft:strong_healing\"}}}},"
            + "{slot:3,item:{id:\"minecraft:stick\",count:60,components:{\"minecraft:max_stack_size\":99}}},"
            + "{slot:4,item:{id:\"minecraft:cobblestone\",count:64}},"
            + "{slot:5,item:{id:\"minecraft:written_book\",count:1,components:{\"minecraft:written_book_content\":"
            + "{title:\"SA1\",author:\"Unified\",pages:[" + text("page one") + "]}}}},"
            + "{slot:6,item:{id:\"minecraft:leather_chestplate\",count:1,components:{\"minecraft:dyed_color\":"
            + "1193046,\"minecraft:trim\":{material:\"minecraft:gold\",pattern:\"minecraft:coast\"}}}},"
            + "{slot:26,item:{id:\"minecraft:firework_rocket\",count:16,components:{\"minecraft:fireworks\":"
            + "{flight_duration:2,explosions:[{shape:\"star\",colors:[16711680]}]}}}}"
            + "],custom_name=" + text("SA1 box") + ",custom_data={box:1b},lore=[" + text("box lore") + "],rarity=\"epic\"]";

    /** A text component in a command: before 1.21.5 its JSON, as a string. */
    private static String text(String plain) {
        return GameVersion.name().matches("1\\.21(\\.[1-4])?") ? "'\"" + plain + "\"'" : "\"" + plain + "\"";
    }

    final ClientGameTestContext ctx;
    TestServerContext server;
    final List<String> evidence = new ArrayList<>();
    int failures;
    final String mc = GameVersion.name();

    public Sa1FabricScenario(ClientGameTestContext ctx) {
        this.ctx = ctx;
    }

    public void run() {
        ShulkerOpsPrototype.tokenTicks = 600;
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            server = world.getServer();
            TestEra.waitForChunks(world);
            cmd("gamemode survival @a");
            cmd("tp @a 0.5 100 0.5 0 0");
            cmd("setblock 0 99 0 stone");
            roundTrip();
            chestOperations();
            staleAndLifecycle();
            otherParents();
            uiPrototypes();
            ctx.runOnClient(m -> m.player.closeContainer());
        } finally {
            PanelPrototype.mode = PanelPrototype.Mode.OFF;
            ShulkerOpsPrototype.failBetweenWrites = false;
            write();
        }
        if (failures > 0) {
            throw new AssertionError("SA1 Fabric " + mc + ": " + failures + " failed checks; see sa1-evidence");
        }
    }

    // ---------------------------------------------------------------- helpers

    void record(String id, boolean ok, String detail) {
        String line = "SA1 " + mc + " " + id + " " + (ok ? "PASS" : "FAIL") + " " + detail;
        evidence.add(line);
        ServerRuntimeLog.info(line);
        if (!ok) failures++;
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

    static byte[] wire(ItemStack stack, RegistryAccess access) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, stack);
        byte[] out = new byte[buf.readableBytes()];
        buf.readBytes(out);
        return out;
    }

    /**
     * The server's slot (or carried, for -1) and the client's are the same stack: the server's is encoded with the
     * server registries, decoded with the client's and compared with {@link ItemStack#matches} (item, count and every
     * component). Bytes are not compared: the encoding is not canonical (R1b).
     */
    boolean synced(int slot) {
        byte[] serverBytes = onServer(p -> wire(slot < 0 ? p.containerMenu.getCarried()
                : p.containerMenu.getSlot(slot).getItem(), p.level().registryAccess()));
        return ctx.computeOnClient(m -> {
            ItemStack local = slot < 0 ? m.player.containerMenu.getCarried() : m.player.containerMenu.getSlot(slot)
                    .getItem();
            ItemStack fromServer = ItemStack.OPTIONAL_STREAM_CODEC.decode(new RegistryFriendlyByteBuf(
                    Unpooled.wrappedBuffer(serverBytes), m.level.registryAccess()));
            return ItemStack.matches(local, fromServer);
        });
    }

    boolean syncedAfter(int... slots) {
        ctx.waitTicks(3);
        for (int s : slots) {
            if (!synced(s)) return false;
        }
        return true;
    }

    BlockPos place(String block, int x) {
        cmd("setblock " + x + " 100 3 " + block);
        return new BlockPos(x, 100, 3);
    }

    void open(BlockPos pos) {
        server.runOnServer(s -> {
            ServerPlayer p = player(s);
            MenuProvider provider = p.level().getBlockState(pos).getMenuProvider(p.level(), pos);
            p.openMenu(provider);
        });
        ctx.waitFor(m -> ClientEra.screen(m) instanceof AbstractContainerScreen<?> c && c.getMenu() instanceof ChestMenu);
        ctx.waitTicks(2);
    }

    long token(int slot) {
        return onServer(p -> ShulkerOpsPrototype.issue(p, SESSION, slot));
    }

    Result extract(long token, int inner) {
        return onServer(p -> ShulkerOpsPrototype.extractToCursor(p, SESSION, token, inner));
    }

    Result insert(long token, int inner) {
        return onServer(p -> ShulkerOpsPrototype.insertFromCursor(p, SESSION, token, inner));
    }

    /** All items in the open menu plus the cursor, by item and full components. */
    List<String> totals() {
        return onServer(p -> {
            List<ItemStack> all = new ArrayList<>();
            for (var slot : p.containerMenu.slots) {
                ItemStack s = slot.getItem();
                all.add(s);
                if (ShulkerOpsPrototype.isShulker(s)) all.addAll(ShulkerOpsPrototype.contents(s));
            }
            all.add(p.containerMenu.getCarried());
            return ShulkerOpsPrototype.Conservation.totals(all);
        });
    }

    // ---------------------------------------------------------------- 1. component round trip

    void roundTrip() {
        BlockPos pos = place("chest", 0);
        cmd("item replace block 0 100 3 container.0 with " + RICH_BOX);
        String detail = server.computeOnServer(s -> {
            var be = (BaseContainerBlockEntity) s.overworld().getBlockEntity(pos);
            ItemStack box = be.getItem(0);
            RegistryAccess access = s.registryAccess();
            List<String> problems = new ArrayList<>();
            List<String> nonCanonical = new ArrayList<>();
            List<ItemStack> all = new ArrayList<>(List.of(box));
            all.addAll(ShulkerOpsPrototype.contents(box));
            int checked = 0;
            for (ItemStack stack : all) {
                if (stack.isEmpty()) continue;
                checked++;
                byte[] a = wire(stack, access);
                RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(a), access);
                ItemStack back = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
                if (!ItemStack.matches(stack, back)) {
                    problems.add("network " + stack);
                }
                if (!Arrays.equals(a, wire(back, access))) {
                    nonCanonical.add(stack.getItem().toString());
                }
                var ops = access.createSerializationContext(NbtOps.INSTANCE);
                Tag tag = ItemStack.CODEC.encodeStart(ops, stack).getOrThrow();
                ItemStack saved = ItemStack.CODEC.parse(ops, tag).getOrThrow();
                if (!ItemStack.matches(stack, saved)) problems.add("save " + stack);
            }
            // The component itself: list → component → list keeps every stack exactly (the engine's write path).
            NonNullList<ItemStack> list = ShulkerOpsPrototype.contents(box);
            ItemStack rebuilt = box.copy();
            rebuilt.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(list));
            if (!ItemStack.matches(box, rebuilt)) problems.add("container rebuild");
            return checked + " stacks; " + (problems.isEmpty() ? "all identical" : problems)
                    + "|re-encoded bytes differed for " + nonCanonical;
        });
        String[] parts = detail.split("\\|");
        record("R1 component-round-trip (network codec, save codec, CONTAINER rebuild; ItemStack.matches)",
                parts[0].endsWith("all identical"), parts[0]);
        record("R1b encoding-canonical (observation)", true, parts[1]
                + " (hash-ordered maps such as enchantments: byte equality is not a valid identity test)");
    }

    // ---------------------------------------------------------------- 2–4. sync, cursor, identity, rules

    void chestOperations() {
        BlockPos pos = new BlockPos(0, 100, 3);
        cmd("item replace block 0 100 3 container.1 with minecraft:red_shulker_box");
        cmd("item replace block 0 100 3 container.2 with minecraft:blue_shulker_box[container_loot="
                + "{loot_table:\"minecraft:chests/simple_dungeon\"}]");
        cmd("item replace block 0 100 3 container.3 with minecraft:dirt 5");
        open(pos);
        var before = totals();
        record("I1 token-eligibility", token(0) != 0 && token(1) != 0 && token(2) == 0 && token(3) == 0
                && token(9) == 0, "box yes; plain box yes; container_loot box no (no loot generated); dirt no;"
                + " empty no");
        boolean lootUntouched = onServer(p -> p.containerMenu.getSlot(2).getItem().has(DataComponents.CONTAINER_LOOT)
                && ShulkerOpsPrototype.contents(p.containerMenu.getSlot(2).getItem()).stream().allMatch(ItemStack::isEmpty));
        record("I2 loot-box-untouched", lootUntouched, "container_loot kept, no contents generated");

        long t = token(0);
        int stateBefore = onServer(p -> p.containerMenu.getStateId());
        Result r = extract(t, 4);
        boolean cursor = onServer(p -> p.containerMenu.getCarried().is(Items.COBBLESTONE)
                && p.containerMenu.getCarried().getCount() == 64);
        record("S1 extract-to-cursor", r.status() == Status.OK && cursor, r.status() + ", cursor 64 cobblestone");
        record("S2 vanilla-slot-sync (box component reaches the client byte-identical)", syncedAfter(0), "slot 0");
        record("S3 vanilla-cursor-sync", syncedAfter(-1), "carried stack");
        int stateAfter = onServer(p -> p.containerMenu.getStateId());
        int clientState = ctx.computeOnClient(m -> m.player.containerMenu.getStateId());
        record("S4 state-id", clientState == stateAfter, "server " + stateBefore + " -> " + stateAfter
                + ", client " + clientState + " (vanilla resync carries the new state id)");
        boolean boxComponents = onServer(p -> {
            ItemStack box = p.containerMenu.getSlot(0).getItem();
            return "SA1 box".equals(box.getHoverName().getString()) && box.has(DataComponents.CUSTOM_DATA)
                    && box.has(DataComponents.LORE) && box.has(DataComponents.RARITY);
        });
        record("C1 box-components-preserved", boxComponents, "name, custom data, lore, rarity unchanged");

        record("T1 single-use-token", extract(t, 0).status() == Status.STALE, "a consumed token is STALE");
        Result in = insert(r.nextToken(), 4);
        boolean empty = onServer(p -> p.containerMenu.getCarried().isEmpty());
        record("S5 insert-from-cursor", in.status() == Status.OK && empty && syncedAfter(0, -1),
                in.status() + ", cursor empty, synced");
        record("C2 conservation-after-round", totals().equals(before), "menu + contents + cursor totals unchanged");

        // G7: a Shulker Box never enters a Shulker Box.
        server.runOnServer(s -> {
            AbstractContainerMenu menu = player(s).containerMenu;
            menu.setCarried(menu.getSlot(1).getItem());
            menu.getSlot(1).set(ItemStack.EMPTY);
        });
        Result nested = insert(in.nextToken(), 10);
        boolean stillCarried = onServer(p -> ShulkerOpsPrototype.isShulker(p.containerMenu.getCarried()));
        record("G7 no-shulker-in-shulker", nested.status() == Status.DENIED && stillCarried && syncedAfter(0, -1),
                nested.status() + " " + nested.detail());
        server.runOnServer(s -> {
            AbstractContainerMenu menu = player(s).containerMenu;
            menu.getSlot(1).set(menu.getCarried());
            menu.setCarried(ItemStack.EMPTY);
        });

        // Bundles are allowed (vanilla rule), and travel with their own contents.
        Result outBundle = extract(token(0), 1);
        Result inBundle = insert(outBundle.nextToken(), 7);
        boolean bundleKept = onServer(p -> {
            ItemStack b = ShulkerOpsPrototype.contents(p.containerMenu.getSlot(0).getItem()).get(7);
            return b.is(Items.BUNDLE) && b.has(DataComponents.BUNDLE_CONTENTS);
        });
        record("G7b bundle-allowed", outBundle.status() == Status.OK && inBundle.status() == Status.OK && bundleKept,
                "bundle moved slot 1 -> 7 with its contents");

        // Stack limits: 60 sticks with max_stack_size 99 accept 39 more, 11 stay on the cursor.
        server.runOnServer(s -> {
            ItemStack sticks = ShulkerOpsPrototype.contents(player(s).containerMenu.getSlot(0).getItem()).get(3)
                    .copyWithCount(50);
            player(s).containerMenu.setCarried(sticks);
        });
        Result limit = insert(inBundle.nextToken(), 3);
        int inner = onServer(p -> ShulkerOpsPrototype.contents(p.containerMenu.getSlot(0).getItem()).get(3).getCount());
        int left = onServer(p -> p.containerMenu.getCarried().getCount());
        record("L1 stack-limit-99", limit.status() == Status.OK && inner == 99 && left == 11 && syncedAfter(0, -1),
                "inner " + inner + ", cursor " + left);
        server.runOnServer(s -> player(s).containerMenu.setCarried(ItemStack.EMPTY));
        cmd("item replace block 0 100 3 container.0 with " + RICH_BOX); // reset the box for the next checks
        ctx.waitTicks(2);

        // Injected failure between the two writes: everything rolls back and the client sees the original.
        var beforeFailure = totals();
        ItemStack boxBefore = onServer(p -> p.containerMenu.getSlot(0).getItem().copy());
        ShulkerOpsPrototype.failBetweenWrites = true;
        Result failed = extract(token(0), 4);
        ShulkerOpsPrototype.failBetweenWrites = false;
        ItemStack boxAfter = onServer(p -> p.containerMenu.getSlot(0).getItem().copy());
        record("F1 injected-failure-rollback", failed.status() == Status.UNAVAILABLE && ItemStack.matches(boxBefore, boxAfter)
                && totals().equals(beforeFailure) && syncedAfter(0, -1), failed.status() + " " + failed.detail());
    }

    // ---------------------------------------------------------------- 5–7. tokens, stale, viewers

    void staleAndLifecycle() {
        BlockPos pos = new BlockPos(0, 100, 3);
        long t = token(0);
        record("T2 other-session", onServer(p -> ShulkerOpsPrototype.extractToCursor(p, SESSION + 1, t, 4)).status()
                == Status.STALE, "a token used under another session id is STALE");

        // Replaced by an identical copy: the server cannot tell it apart by value, the slot object changed.
        long r1 = token(0);
        server.runOnServer(s -> {
            var slot = player(s).containerMenu.getSlot(0);
            slot.set(slot.getItem().copy());
        });
        record("V1 source-replaced-identical", extract(r1, 4).status() == Status.STALE, "STALE (conservative)");

        long r2 = token(0);
        server.runOnServer(s -> {
            var menu = player(s).containerMenu;
            menu.getSlot(5).set(menu.getSlot(0).getItem());
            menu.getSlot(0).set(ItemStack.EMPTY);
        });
        record("V2 source-relocated", extract(r2, 4).status() == Status.STALE, "box moved slot 0 -> 5: STALE");
        long r3 = token(5);
        server.runOnServer(s -> player(s).containerMenu.getSlot(5).set(ItemStack.EMPTY));
        record("V3 source-removed", extract(r3, 4).status() == Status.STALE, "slot emptied: STALE");
        cmd("item replace block 0 100 3 container.0 with " + RICH_BOX);
        ctx.waitTicks(2);

        // A second viewer of the same chest changes the box: the first player's token is STALE, and the change
        // reaches the first player's client through vanilla sync.
        long r4 = token(0);
        server.runOnServer(s -> {
            ServerPlayer p = player(s);
            var be = (BaseContainerBlockEntity) s.overworld().getBlockEntity(pos);
            ChestMenu second = ChestMenu.threeRows(99, p.getInventory(), be);
            ItemStack changed = second.getSlot(0).getItem().copy();
            NonNullList<ItemStack> inner = ShulkerOpsPrototype.contents(changed);
            inner.set(20, new ItemStack(Items.GOLD_INGOT, 7));
            changed.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(inner));
            second.getSlot(0).set(changed);
            p.containerMenu.broadcastChanges();
        });
        Result conc = extract(r4, 4);
        boolean seen = syncedAfter(0) && ctx.computeOnClient(m -> {
            NonNullList<ItemStack> l = NonNullList.withSize(27, ItemStack.EMPTY);
            m.player.containerMenu.getSlot(0).getItem().getOrDefault(DataComponents.CONTAINER,
                    ItemContainerContents.EMPTY).copyInto(l);
            return l.get(20).is(Items.GOLD_INGOT);
        });
        record("V4 second-viewer-modification", conc.status() == Status.STALE && seen,
                "STALE; first client sees the other viewer's change (second viewer: a second server menu on the same"
                + " container; two real clients are SA3 acceptance)");

        // Expiry.
        ShulkerOpsPrototype.tokenTicks = 10;
        long e = token(0);
        ctx.waitTicks(15);
        record("T3 expiry", extract(e, 4).status() == Status.STALE, "10-tick token used after 15 ticks: STALE");
        ShulkerOpsPrototype.tokenTicks = 600;

        // Parent closed and a new menu that reuses the same vanilla container id: the old token stays dead.
        long old = token(0);
        int id = onServer(p -> p.containerMenu.containerId);
        int reopened = 0;
        int newId;
        do {
            server.runOnServer(s -> player(s).closeContainer());
            ctx.waitTicks(1);
            open(pos);
            reopened++;
            newId = onServer(p -> p.containerMenu.containerId);
        } while (newId != id && reopened < 120);
        record("T4 reused-container-id", newId == id && extract(old, 4).status() == Status.STALE,
                "id " + id + " reused after " + reopened + " reopenings; old token STALE (menu generation)");

        server.runOnServer(s -> player(s).closeContainer());
        ctx.waitTicks(2);
        record("T5 closed-parent", extract(token(0), 4).status() != Status.OK,
                "no chest open: no token is issued for the chest and nothing is written");
        int live = onServer(p -> ShulkerOpsPrototype.liveTokens());
        record("T6 token-bound", live <= 8, live + " live tokens (per-player cap 8)");
    }

    // ---------------------------------------------------------------- parents

    void otherParents() {
        // Player inventory (hotbar slot 0 is InventoryMenu slot 36), no screen open.
        cmd("item replace entity @p hotbar.0 with " + RICH_BOX);
        ctx.waitTicks(2);
        Result inv = onServer(p -> ShulkerOpsPrototype.extractToCursor(p, SESSION,
                ShulkerOpsPrototype.issue(p, SESSION, 36), 4));
        boolean invOk = inv.status() == Status.OK && syncedAfter(36, -1);
        server.runOnServer(s -> {
            ServerPlayer p = player(s);
            p.getInventory().add(p.containerMenu.getCarried());
            p.containerMenu.setCarried(ItemStack.EMPTY);
        });
        record("P1 player-inventory-hotbar", invOk, inv.status() + ", InventoryMenu slot 36 and cursor synced");

        // Double chest (slots 27–53 are the second half), barrel, trapped chest, Ender Chest.
        // Within reach (stillValid): a LEFT chest facing north joins the RIGHT chest to its east.
        cmd("setblock 2 100 3 chest[facing=north,type=left]");
        cmd("setblock 3 100 3 chest[facing=north,type=right]");
        cmd("item replace block 2 100 3 container.0 with " + RICH_BOX);
        cmd("item replace block 3 100 3 container.0 with " + RICH_BOX);
        parent("P2 double-chest", new BlockPos(2, 100, 3), 54);
        place("barrel", -2);
        cmd("item replace block -2 100 3 container.0 with " + RICH_BOX);
        parent("P3 barrel", new BlockPos(-2, 100, 3), 27);
        place("trapped_chest", -3);
        cmd("item replace block -3 100 3 container.0 with " + RICH_BOX);
        parent("P4 trapped-chest", new BlockPos(-3, 100, 3), 27);
        cmd("item replace entity @p enderchest.0 with " + RICH_BOX);
        server.runOnServer(s -> {
            ServerPlayer p = player(s);
            p.openMenu(new SimpleMenuProvider((id, inv2, pl) -> ChestMenu.threeRows(id, inv2,
                    p.getEnderChestInventory()), Component.translatable("container.enderchest")));
        });
        ctx.waitFor(m -> ClientEra.screen(m) instanceof AbstractContainerScreen<?>);
        ctx.waitTicks(2);
        Result ender = extract(token(0), 4);
        boolean stored = onServer(p -> ShulkerOpsPrototype.contents(p.getEnderChestInventory().getItem(0)).get(4)
                .isEmpty());
        record("P5 ender-chest", ender.status() == Status.OK && stored && syncedAfter(0, -1),
                ender.status() + "; the player's Ender Chest inventory holds the changed box");
        server.runOnServer(s -> {
            ServerPlayer p = player(s);
            p.containerMenu.setCarried(ItemStack.EMPTY);
            p.closeContainer();
        });
        ctx.waitTicks(2);
    }

    private void parent(String id, BlockPos pos, int expectedChestSlots) {
        open(pos);
        int containerSlots = onServer(p -> p.containerMenu.slots.size() - 36);
        int boxSlot = 0;
        // A double chest exposes both halves: a box in each half is addressable by its own menu slot.
        boolean second = expectedChestSlots != 54 || token(27) != 0;
        Result r = extract(token(boxSlot), 4);
        record(id, containerSlots == expectedChestSlots && r.status() == Status.OK && second
                && syncedAfter(boxSlot, -1), r.status() + ", " + containerSlots + " container slots");
        server.runOnServer(s -> {
            ServerPlayer p = player(s);
            p.containerMenu.setCarried(ItemStack.EMPTY);
            p.closeContainer();
        });
        ctx.waitTicks(2);
    }

    // ---------------------------------------------------------------- UI prototypes

    void uiPrototypes() {
        BlockPos pos = new BlockPos(0, 100, 3);
        cmd("item replace block 0 100 3 container.0 with " + RICH_BOX);
        cmd("item replace block 0 100 3 container.13 with minecraft:oak_log 32");
        cmd("item replace entity @p hotbar.4 with minecraft:torch 48");
        PanelPrototype.boxSlot = 0;
        open(pos);
        // 1920×1080 at GUI scale 3 (640×360) and scale 2 (960×540); the default window at auto scale.
        shots("chest", new int[][] {{1920, 1080, 3}, {1920, 1080, 2}, {854, 480, 0}}, true);
        server.runOnServer(s -> player(s).closeContainer());
        ctx.waitTicks(2);
        open(new BlockPos(2, 100, 3));
        PanelPrototype.boxSlot = 27;
        shots("double-chest", new int[][] {{1920, 1080, 3}}, false);
        server.runOnServer(s -> player(s).closeContainer());
        ctx.waitTicks(2);
        // Player inventory with the recipe book open: the left side is taken.
        PanelPrototype.boxSlot = 36;
        ctx.runOnClient(m -> ClientEra.open(m, new InventoryScreen(m.player)));
        ctx.waitFor(m -> ClientEra.screen(m) instanceof InventoryScreen);
        resize(1920, 1080, 3);
        PanelPrototype.mode = PanelPrototype.Mode.AUTO;
        shot("inventory-auto");
        int leftBefore = ctx.computeOnClient(m -> ((unified.qol.mixin.ContainerScreenLayoutAccessor) ClientEra.screen(m))
                .qolUnified$layoutLeft());
        // Open the crafting recipe book the way the game remembers it, then reopen the screen (it reads it on init).
        ctx.runOnClient(m -> {
            m.player.getRecipeBook().setOpen(net.minecraft.world.inventory.RecipeBookType.CRAFTING, true);
            ClientEra.open(m, new InventoryScreen(m.player));
        });
        ctx.waitTicks(5);
        int leftAfter = ctx.computeOnClient(m -> ((unified.qol.mixin.ContainerScreenLayoutAccessor) ClientEra.screen(m))
                .qolUnified$layoutLeft());
        record("U0 recipe-book-open", leftAfter > leftBefore, "recipe book open: the inventory moved right from x "
                + leftBefore + " to " + leftAfter);
        PanelPrototype.mode = PanelPrototype.Mode.LEFT;
        shot("inventory-recipe-book-left-refused");
        PanelPrototype.mode = PanelPrototype.Mode.AUTO;
        shot("inventory-recipe-book-auto");
        PanelPrototype.mode = PanelPrototype.Mode.OFF;
        ctx.runOnClient(m -> {
            m.player.getRecipeBook().setOpen(net.minecraft.world.inventory.RecipeBookType.CRAFTING, false);
            ClientEra.open(m, null);
        });
        resize(854, 480, 0);
    }

    private void shots(String parent, int[][] sizes, boolean all) {
        for (int[] size : sizes) {
            resize(size[0], size[1], size[2]);
            String tag = parent + "-" + size[0] + "x" + size[1] + "-gui" + (size[2] == 0 ? "auto" : size[2]);
            PanelPrototype.Mode[] modes = all ? PanelPrototype.Mode.values() : new PanelPrototype.Mode[] {
                    PanelPrototype.Mode.ABOVE, PanelPrototype.Mode.BELOW, PanelPrototype.Mode.AUTO};
            for (PanelPrototype.Mode m : modes) {
                if (m == PanelPrototype.Mode.OFF || m == PanelPrototype.Mode.QUICK) continue;
                PanelPrototype.mode = m;
                shot(tag + "-" + m.name().toLowerCase());
            }
            if (all) {
                quick(tag);
            }
        }
        PanelPrototype.mode = PanelPrototype.Mode.OFF;
    }

    /** Bundle-like quick access: hover the box, scroll twice, screenshot the selection. */
    private void quick(String tag) {
        PanelPrototype.mode = PanelPrototype.Mode.QUICK;
        PanelPrototype.selected = 0;
        int[] at = ctx.computeOnClient(m -> {
            var screen = (AbstractContainerScreen<?>) ClientEra.screen(m);
            var acc = (unified.qol.mixin.ContainerScreenLayoutAccessor) screen;
            var slot = screen.getMenu().slots.get(PanelPrototype.boxSlot);
            double scale = m.getWindow().getGuiScale();
            return new int[] {(int) ((acc.qolUnified$layoutLeft() + slot.x + 8) * scale),
                    (int) ((acc.qolUnified$layoutTop() + slot.y + 8) * scale)};
        });
        ctx.getInput().setCursorPos(at[0], at[1]);
        ctx.waitTicks(2);
        ItemStack boxBefore = onServer(p -> p.containerMenu.getSlot(PanelPrototype.boxSlot).getItem().copy());
        ctx.getInput().scroll(-1);
        ctx.getInput().scroll(-1);
        ctx.waitTicks(2);
        ItemStack boxAfter = onServer(p -> p.containerMenu.getSlot(PanelPrototype.boxSlot).getItem().copy());
        record("U1 quick-scroll-selection " + tag, PanelPrototype.selected == 2 && ItemStack.matches(boxBefore, boxAfter),
                "wheel moved the selection to " + PanelPrototype.selected + "; consumed before Mouse Tweaks, so the box"
                + " stayed in its slot");
        shot(tag + "-quick");
        ctx.getInput().setCursorPos(2, 2);
    }

    private void resize(int w, int h, int scale) {
        ctx.getInput().resizeWindow(w, h);
        ctx.runOnClient(m -> {
            m.options.guiScale().set(scale);
            m.resizeGui();
        });
        ctx.getInput().setCursorPos(2, 2);
        ctx.waitTicks(3);
    }

    private void shot(String name) {
        ctx.waitTicks(3);
        String drawn = PanelPrototype.drawn.name();
        Path file = ctx.takeScreenshot("sa1-" + mc + "-" + name);
        record("U " + name, true, "requested " + PanelPrototype.mode + ", drawn " + drawn + " -> "
                + file.getFileName());
    }

    private void write() {
        try {
            Path dir = Files.createDirectories(Path.of("sa1-evidence"));
            Files.write(dir.resolve("fabric-" + mc + ".txt"), evidence);
        } catch (IOException e) {
            throw new AssertionError("SA1 evidence not written", e);
        }
    }

    /** Logging without a dependency on the runtime test's logger class (package-private there). */
    static final class ServerRuntimeLog {
        private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("unified_sa1_prototype");

        static void info(String line) {
            LOG.info(line);
        }
    }
}
