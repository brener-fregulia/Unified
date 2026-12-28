package unified.qol.dev;

import com.mojang.blaze3d.platform.InputConstants;
import unified.client.era.ClientEra;
import unified.qol.core.era.SlotLookup;
import unified.qol.QolUnifiedClient;
import unified.qol.core.CoreRuntime;
import unified.qol.core.FeatureState;
import unified.qol.mixin.ContainerScreenSlotsAccessor;
import unified.test.era.TestEra;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Development-only client game test for Inventory Mouse Tweaks (mouse-tweaks-v1.md §10), in a disposable
 * singleplayer world inside {@code build/run-gametest-mousetweaks}. Gestures are driven with real cursor positions
 * and buttons; after each scenario the client's predicted menu is compared slot by slot with the server's, and
 * item totals are checked.
 */
final class MouseTweaksGameTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified_dev");
    private static final String ID = "mouse_tweaks";
    private static final int LEFT = com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;
    private static final int RIGHT = com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT;
    private static final String BLOCK = "0 100 2";

    private final ClientGameTestContext ctx;
    private TestServerContext server;
    private final Map<Integer, double[]> centers = new HashMap<>();

    MouseTweaksGameTest(ClientGameTestContext ctx) {
        this.ctx = ctx;
    }

    void run() { run(false); }

    void run(boolean sorting) {
        on(core -> check(core.lifecycle().state(ID) == FeatureState.ACTIVE, "enabled by default"));
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            server = world.getServer();
            TestEra.waitForChunks(world);
            server.runCommand("gamemode survival @a");
            server.runCommand("difficulty peaceful");
            server.runCommand(TestEra.gameRule("random_tick_speed", 0));
            server.runCommand("fill -3 99 -3 3 99 5 stone");
            server.runCommand("fill -3 100 -3 3 103 5 air");
            server.runCommand("tp @a 0.5 100 0.5 0 35");
            ctx.runOnClient(mc -> {
                mc.options.guiScale().set(2);
                mc.resizeGui();
            });
            ctx.waitTicks(5);
            if (sorting) {
                sortInventory();
                return;
            }
            rightDrag();
            leftCollect();
            vanillaEvenSplit();
            shiftDragChest();
            shiftCollectWithCursor();
            shiftDoubleClick(true);
            shiftDoubleClick(false);
            resultSlotsUntouched();
            wheelChest();
            wheelInventoryAndRestrictions();
            furnace();
            cancellation();
            disabled();
            repeatedLeftDrag();
            creative();
        }
    }

    // MT-AC-1, MT-AC-2: one item per visit, revisits, restricted and incompatible slots.
    private void rightDrag() {
        clear();
        server.runCommand("item replace entity @a hotbar.0 with stone 10");
        server.runCommand("item replace entity @a inventory.5 with dirt 1"); // menu slot 14
        openInventory();
        int total = total();
        click(36, LEFT); // pick up the 10 stone
        hold(9, RIGHT);
        for (int slot : new int[] {10, 11, 0, 14, 12, 13, 12}) { // 0: crafting result, 14: dirt, 12 revisited
            moveTo(slot);
        }
        release(RIGHT);
        check(count(9) == 1 && count(10) == 1 && count(11) == 1 && count(13) == 1, "one per visited slot: " + ctx.computeOnClient(mc -> describe(menu(mc))));
        check(count(12) == 2, "a revisit places another item, was " + count(12));
        check(count(0) == 0, "nothing in the crafting result");
        check(item(14).getItem().toString().contains("dirt") && count(14) == 1, "incompatible slot untouched");
        check(carried() == 4, "the remainder stays on the cursor, was " + carried());
        shot("01-right-drag");
        click(36, LEFT);
        synced(total);
    }

    // MT-AC-3: collection into the cursor, remainders, maximum stack.
    private void leftCollect() {
        clear();
        server.runCommand("item replace entity @a inventory.11 with stone 5"); // menu slot 20
        server.runCommand("item replace entity @a inventory.12 with stone 5"); // 21
        server.runCommand("item replace entity @a inventory.13 with stone 60"); // 22: would overflow, skipped
        server.runCommand("item replace entity @a inventory.14 with stone 3"); // 23
        openInventory();
        int total = total();
        click(23, LEFT); // cursor: 3 stone
        hold(20, LEFT);
        moveTo(21);
        moveTo(22);
        release(LEFT);
        check(carried() == 13, "3 + 5 + 5 collected, was " + carried());
        check(count(20) == 0 && count(21) == 0, "collected slots emptied");
        check(count(22) == 60, "a slot that would overflow the cursor is skipped");
        click(23, LEFT);
        synced(total);
    }

    // Q-MT3: a first slot that does not match keeps vanilla's even split.
    private void vanillaEvenSplit() {
        clear();
        server.runCommand("item replace entity @a hotbar.0 with stone 9");
        openInventory();
        int total = total();
        click(36, LEFT);
        hold(27, LEFT);
        moveTo(28);
        moveTo(29);
        release(LEFT);
        check(count(27) == 3 && count(28) == 3 && count(29) == 3, "vanilla even split, was " + count(27) + "/"
                + count(28) + "/" + count(29));
        synced(total);
    }

    // MT-AC-4: Shift + drag quick-moves each stack once, with the chest's rules.
    private void shiftDragChest() {
        clear();
        openBlock("chest", "{Items:[{Slot:0b,id:\"stone\",count:10},{Slot:1b,id:\"dirt\",count:5},"
                + "{Slot:2b,id:\"oak_log\",count:3}]}");
        int total = total();
        shiftHold(0);
        moveTo(1);
        moveTo(2);
        moveTo(1); // revisit: nothing more
        shiftRelease();
        check(count(0) == 0 && count(1) == 0 && count(2) == 0, "chest slots quick-moved: " + ctx.computeOnClient(mc -> describe(menu(mc))));
        shot("02-shift-drag-chest");
        synced(total);
        close();
    }

    // Shift + drag with a matching item on the cursor still quick-moves each visited stack; nothing is spread.
    private void shiftCollectWithCursor() {
        clear();
        server.runCommand("item replace entity @a hotbar.8 with stone 1"); // chest menu slot 62
        openBlock("chest", "{Items:[{Slot:0b,id:\"stone\",count:10},{Slot:1b,id:\"stone\",count:6},"
                + "{Slot:2b,id:\"stone\",count:3},{Slot:3b,id:\"dirt\",count:4}]}");
        int total = total();
        click(62, LEFT); // cursor: 1 stone
        shiftHold(0);
        moveTo(1);
        moveTo(2);
        moveTo(3); // unrelated item: untouched
        shiftRelease();
        check(count(0) == 0 && count(1) == 0 && count(2) == 0, "visited stone quick-moved: "
                + ctx.computeOnClient(mc -> describe(menu(mc))));
        check(count(3) == 4, "dirt untouched");
        check(carried() == 1, "cursor unchanged, was " + carried());
        check(ctx.computeOnClient(mc -> mc.player.containerMenu.slots.subList(0, 27).stream()
                .noneMatch(sl -> sl.getItem().getItem().toString().contains("stone"))), "nothing spread into the chest");
        synced(total);
        close();
    }

    /**
     * Vanilla's Shift + double-click with an item on the cursor moves every matching stack of the clicked side, with
     * the feature on (its Shift + collect gesture must leave this to vanilla) and off: chest to player, player to
     * chest, unrelated items untouched, a nearly full destination keeps the rest, cursor unchanged, server agrees.
     */
    private void shiftDoubleClick(boolean enabled) {
        setEnabled(enabled);
        String label = enabled ? "on" : "off";
        // Chest to player: three stone stacks, dirt stays.
        clear();
        server.runCommand("item replace entity @a hotbar.8 with stone 1");
        openBlock("chest", "{Items:[{Slot:0b,id:\"stone\",count:10},{Slot:1b,id:\"stone\",count:20},"
                + "{Slot:5b,id:\"stone\",count:5},{Slot:2b,id:\"dirt\",count:7}]}");
        int total = total();
        click(62, LEFT);
        shiftDoubleClickSlot(1);
        check(count(0) == 0 && count(1) == 0 && count(5) == 0, label + ": all chest stone moved: "
                + ctx.computeOnClient(mc -> describe(menu(mc))));
        check(count(2) == 7, label + ": dirt stays in the chest");
        check(carried() == 1, label + ": cursor unchanged");
        check(ctx.computeOnClient(mc -> menu(mc).slots.subList(27, 63).stream().filter(sl -> sl.getItem().getItem()
                .toString().contains("stone")).mapToInt(sl -> sl.getItem().getCount()).sum()) == 35,
                label + ": 35 stone in the player inventory");
        shot("05-shift-double-click-chest-" + label);
        synced(total);
        close();

        // Player to chest: stone from main inventory and hotbar (one container), dirt stays.
        clear();
        server.runCommand("item replace entity @a inventory.0 with stone 12"); // 27
        server.runCommand("item replace entity @a inventory.3 with stone 8"); // 30
        server.runCommand("item replace entity @a hotbar.1 with stone 4"); // 55
        server.runCommand("item replace entity @a inventory.1 with dirt 9"); // 28
        server.runCommand("item replace entity @a hotbar.8 with stone 1");
        openBlock("chest", "{Items:[]}");
        total = total();
        click(62, LEFT);
        shiftDoubleClickSlot(27);
        check(count(27) == 0 && count(30) == 0 && count(55) == 0, label + ": all player stone moved: "
                + ctx.computeOnClient(mc -> describe(menu(mc))));
        check(count(28) == 9, label + ": dirt stays with the player");
        check(countOf("stone") == 24 && carried() == 1, label + ": 24 stone in the chest, cursor 1");
        synced(total);
        close();

        // Nearly full destination: only what fits moves; the rest stays, nothing is lost.
        clear();
        StringBuilder items = new StringBuilder("{Items:[");
        for (int i = 0; i < 26; i++) {
            items.append("{Slot:").append(i).append("b,id:\"dirt\",count:64},");
        }
        items.append("{Slot:26b,id:\"stone\",count:60}]}");
        server.runCommand("item replace entity @a inventory.0 with stone 10");
        server.runCommand("item replace entity @a inventory.1 with stone 10");
        server.runCommand("item replace entity @a hotbar.8 with stone 1");
        openBlock("chest", items.toString());
        total = total();
        click(62, LEFT);
        shiftDoubleClickSlot(27);
        check(count(26) == 64, label + ": the chest stack filled to 64");
        check(count(27) + count(28) == 16, label + ": 16 stone stay with the player, was " + (count(27) + count(28)));
        check(carried() == 1, label + ": cursor unchanged");
        synced(total);
        close();
        setEnabled(true);
    }

    /** Shift + left double-click in place: press, release, press, release, one tick apart (vanilla's double-click). */
    private void shiftDoubleClickSlot(int slot) {
        moveTo(slot);
        shiftButton(com.mojang.blaze3d.platform.InputConstants.PRESS);
        shiftButton(com.mojang.blaze3d.platform.InputConstants.RELEASE);
        shiftButton(com.mojang.blaze3d.platform.InputConstants.PRESS);
        shiftButton(com.mojang.blaze3d.platform.InputConstants.RELEASE);
        ctx.waitTicks(3);
    }

    // MT-AC-5: dragging over a crafting result never crafts.
    private void resultSlotsUntouched() {
        clear();
        server.runCommand("item replace entity @a hotbar.0 with oak_log 4");
        openBlock("crafting_table", "");
        // Crafting menu: 0 result, 1–9 grid, 10–36 main, 37–45 hotbar.
        click(37, LEFT);
        click(1, RIGHT); // one log in the grid: the result shows 4 planks
        click(37, LEFT);
        check(count(0) == 4, "result preview present");
        shiftHold(10);
        moveTo(0);
        moveTo(1);
        shiftRelease();
        check(count(1) == 0, "the grid input was quick-moved like any stack");
        check(countOf("planks") == 0 && countOf("oak_log") == 4, "nothing crafted from the result slot");
        synced(4); // the four logs; the result preview vanished with its input
        close();
    }

    // MT-AC-6, MT-AC-7, MT-AC-9: push, pull, fractional deltas, the per-event cap, nonstackables, search order.
    private void wheelChest() {
        clear();
        openBlock("chest", "{Items:[{Slot:0b,id:\"stone\",count:20},{Slot:1b,id:\"diamond_sword\",count:1}]}");
        int total = total();
        // Chest menu: 0–26 chest, 27–53 main, 54–62 hotbar. last_to_first: the last hotbar slot is first.
        scrollOver(0, -1);
        check(count(0) == 19 && count(62) == 1, "one notch down pushes one, to the last free slot");
        scrollOver(0, -1);
        check(count(62) == 2, "a matching stack with room comes first");
        scrollOver(0, 1);
        check(count(0) == 19 && count(62) == 1, "one notch up pulls one back, was " + count(0) + "/" + count(62));
        // MT-AC-17: two large wheel events in the same client tick. The first uses the whole 24-click budget
        // (8 three-click transfers); the second finds no budget and moves nothing, and nothing is queued.
        moveTo(0);
        ctx.runOnClient(mc -> {
            var mouse = (net.fabricmc.fabric.mixin.client.gametest.input.MouseHandlerAccessor) mc.mouseHandler;
            mouse.invokeOnScroll(mc.getWindow().handle(), 0, -20);
            mouse.invokeOnScroll(mc.getWindow().handle(), 0, -20);
        });
        ctx.waitTicks(3);
        check(count(0) == 11 && count(62) == 9, "8 items, then none in the same tick, was " + count(0));
        synced(total);
        close();
    }

    private void wheelInventoryAndRestrictions() {
        clear();
        server.runCommand("item replace entity @a inventory.0 with stone 20"); // menu slot 9
        server.runCommand("item replace entity @a inventory.1 with diamond_sword 1"); // 10
        server.runCommand("item replace entity @a inventory.2 with bundle[bundle_contents=[{id:\"stone\",count:1}]] 1"); // 11
        openInventory();
        int total = total();
        for (int i = 0; i < 4; i++) {
            scrollOver(9, -0.25);
        }
        check(count(9) == 19 && count(44) == 1, "four quarter notches move one item to the hotbar, last first");
        scrollOver(9, -20);
        check(count(9) == 11, "one event moves at most 8, was " + count(9));
        scrollOver(44, -1);
        check(count(44) == 8 && count(9) == 12, "the hotbar pushes back onto the main stack");
        scrollOver(10, -1);
        check(count(10) == 0 && count(43) == 1, "a nonstackable moves whole, to the next free hotbar slot");
        int bundleBefore = count(11);
        scrollOver(11, -1);
        check(count(11) == bundleBefore, "the bundle keeps vanilla's wheel");
        setSetting("wheel_direction", "inverted");
        int before = count(9);
        scrollOver(9, 1);
        check(count(9) == before - 1, "inverted: up pushes");
        setSetting("wheel_direction", "normal");
        setSetting("wheel_search_order", "first_to_last");
        server.runCommand("item replace entity @a inventory.20 with oak_log 3"); // 29
        ctx.waitTicks(2);
        scrollOver(29, -1);
        check(count(36) == 1, "first_to_last: the first hotbar slot, was " + count(36));
        setSetting("wheel_search_order", "last_to_first");
        shot("03-wheel-inventory");
        synced(total + 3); // the three logs added above
        close();
    }

    // Restricted slots: furnace input and fuel rules, result excluded.
    private void furnace() {
        clear();
        // Dirt neither smelts nor burns, so the furnace never starts and the totals stay exact.
        server.runCommand("item replace entity @a hotbar.0 with dirt 4");
        server.runCommand("item replace entity @a hotbar.1 with coal 4");
        openBlock("furnace", "");
        // Furnace menu: 0 input, 1 fuel, 2 result, 3–29 main, 30–38 hotbar.
        int total = total();
        scrollOver(30, -1);
        check(count(0) == 1 && count(1) == 0, "dirt goes to the input slot, never the fuel or result");
        scrollOver(31, -1);
        check(count(1) == 1 && count(0) == 1, "coal goes to the fuel slot");
        check(count(2) == 0, "result untouched");
        synced(total);
        close();
    }

    // Gesture cancellation: closing the screen mid-drag sends nothing more.
    private void cancellation() {
        clear();
        server.runCommand("item replace entity @a hotbar.0 with stone 10");
        openInventory();
        click(36, LEFT);
        hold(9, RIGHT);
        moveTo(10);
        close(); // the normal close path: the carried stack goes back into the inventory
        openInventory();
        ctx.getInput().releaseMouse(RIGHT); // released over the new screen, never in the world
        ctx.waitTicks(2);
        check(total() == 10 && carried() == 0, "nothing lost or dropped: " + ctx.computeOnClient(mc ->
                describe(menu(mc))));
        String before = ctx.computeOnClient(mc -> describe(menu(mc)));
        moveTo(11);
        moveTo(12);
        check(before.equals(ctx.computeOnClient(mc -> describe(menu(mc)))), "no clicks after the cancelled gesture");
        synced(10);
        close();
    }

    // MT-AC-13: OFF restores vanilla's right-drag (one per slot, no revisits).
    private void disabled() {
        setEnabled(false);
        clear();
        server.runCommand("item replace entity @a hotbar.0 with stone 10");
        openInventory();
        click(36, LEFT);
        hold(9, RIGHT);
        moveTo(10);
        moveTo(9);
        release(RIGHT);
        check(count(9) == 1 && count(10) == 1, "vanilla right-drag: no second item on revisit");
        click(36, LEFT);
        synced(10);
        close();
        setEnabled(true);
    }

    /**
     * US2.2 fix: a left drag with a full cursor over slots that already hold the same item is vanilla's even split,
     * every time. Before the fix the press on a matching stack started a collection that could take nothing (the cursor
     * was full), so the second distribution over a dispenser did nothing. Checked with the feature off (vanilla
     * baseline) and on, in a dispenser and a chest with nearly full and incompatible slots; items are conserved.
     */
    private void repeatedLeftDrag() {
        int[] nine = {0, 1, 2, 3, 4, 5, 6, 7, 8};
        String[] dispenser = new String[2];
        for (boolean enabled : new boolean[] {false, true}) {
            setEnabled(enabled);
            String[] rounds = twoDrags("dispenser", "", nine);
            for (int slot : nine) {
                check(count(slot) == 14, (enabled ? "on" : "off") + ": 7 + 7 in dispenser slot " + slot + ", "
                        + rounds[1]);
            }
            check(rounds[0].contains("cursor=1") && rounds[1].contains("cursor=1"),
                    "one item left on the cursor after each round: " + rounds[0] + " / " + rounds[1]);
            if (enabled) {
                shot("15-dispenser-second-left-drag");
            }
            dispenser[enabled ? 1 : 0] = rounds[1];
            finish();
        }
        check(dispenser[0].equals(dispenser[1]), "dispenser: on matches the vanilla baseline");

        // A chest: a nearly full stack (60), an incompatible stack (dirt), a small stack and an empty slot.
        String nbt = "{Items:[{Slot:0b,id:\"stone\",count:60},{Slot:1b,id:\"dirt\",count:5},"
                + "{Slot:2b,id:\"stone\",count:5}]}";
        String[] chest = new String[2];
        for (boolean enabled : new boolean[] {false, true}) {
            setEnabled(enabled);
            String[] rounds = twoDrags("chest", nbt, new int[] {0, 1, 2, 3});
            check(count(0) <= 64 && count(1) == 5, "the stack limit and the incompatible slot hold: " + rounds[1]);
            chest[enabled ? 1 : 0] = rounds[0] + " | " + rounds[1];
            finish();
        }
        check(chest[0].equals(chest[1]), "chest: on matches the vanilla baseline\noff " + chest[0] + "\non  " + chest[1]);
        setEnabled(true);

        // Collection still starts on a matching stack when the cursor can take it (Q-MT3).
        clear();
        server.runCommand("item replace entity @a hotbar.0 with stone 10");
        server.runCommand("item replace entity @a inventory.0 with stone 5"); // menu slot 9
        server.runCommand("item replace entity @a inventory.1 with stone 5"); // 10
        openInventory();
        click(36, LEFT);
        hold(9, LEFT);
        moveTo(10);
        release(LEFT);
        check(carried() == 20 && count(9) == 0 && count(10) == 0, "collection unchanged, cursor " + carried());
        click(36, LEFT);
        synced(20);
        close();
    }

    private int dragTotal;

    /**
     * Two full stacks of stone in the hotbar; each round picks one up and left-drags it over {@code path}. Returns the
     * menu after each round. The first round's remainder goes back to its hotbar slot before the second.
     */
    private String[] twoDrags(String block, String nbt, int[] path) {
        clear();
        server.runCommand("item replace entity @a hotbar.0 with stone 64");
        server.runCommand("item replace entity @a hotbar.1 with stone 64");
        openBlock(block, nbt);
        dragTotal = total();
        int hotbar = ctx.computeOnClient(mc -> menu(mc).slots.size()) - 9;
        String[] rounds = new String[2];
        for (int round = 0; round < 2; round++) {
            click(hotbar + round, LEFT);
            check(carried() == 64, "a full stack on the cursor");
            hold(path[0], LEFT);
            for (int i = 1; i < path.length; i++) {
                moveTo(path[i]);
            }
            release(LEFT);
            rounds[round] = ctx.computeOnClient(mc -> describe(menu(mc)));
            LOGGER.info("[mousetweaks] {} round {}: {}", block, round + 1, rounds[round]);
            click(hotbar, LEFT); // the remainder back to the first hotbar slot
        }
        return rounds;
    }

    private void finish() {
        synced(dragTotal);
        close();
    }

    // MT-AC-12: the creative inventory is untouched.
    private void creative() {
        clear();
        server.runCommand("gamemode creative @a");
        server.runCommand("item replace entity @a hotbar.0 with stone 10");
        ctx.waitTicks(2);
        ctx.getInput().pressKey(o -> o.keyInventory);
        ctx.waitForScreen(CreativeModeInventoryScreen.class);
        ctx.waitTicks(2);
        ctx.runOnClient(mc -> check(!(ClientEra.screen(mc) instanceof InventoryScreen), "creative screen"));
        locateSlots();
        int stone = ctx.computeOnClient(mc -> menu(mc).slots.stream().filter(sl -> sl.getItem().getCount() == 10)
                .mapToInt(sl -> sl.index).findFirst().orElse(-1));
        check(stone >= 0 && centers.containsKey(stone), "hotbar stack visible in the creative inventory");
        scrollOver(stone, -3); // would push three items with the wheel outside creative
        check(ctx.computeOnClient(mc -> mc.player.getInventory().getItem(0).getCount()) == 10,
                "the wheel does nothing in the creative inventory");
        shot("04-creative");
        close();
        check(ctx.computeOnClient(mc -> mc.player.getInventory().getItem(0).getCount()) == 10, "unchanged");
        server.runCommand("gamemode survival @a");
    }

    // ---- Helpers ----

    // IS1 shares the disposable world, real mouse and menu assertions with Mouse Tweaks.
    private void sortInventory() {
        String feature = "inventory_sort";
        on(core -> {
            var choice = core.choices().get(feature);
            core.saveAndApply(Map.of(feature, choice.withSettings(choice.settings()
                    .with("player_key", "k").with("storage_key", "shift_k"))));
        });
        clear();
        server.runCommand("item replace entity @a inventory.4 with stone 11");
        server.runCommand("item replace entity @a inventory.6 with stone 3");
        server.runCommand("item replace entity @a hotbar.0 with dirt 2");
        openInventory();
        shot("is1-player");
        // The search field must own the shortcut while focused.
        sendKey(InputConstants.KEY_F, 'f', InputConstants.MOD_CONTROL);
        ctx.waitTicks(1);
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc).getFocused() instanceof net.minecraft.client.gui.components.EditBox),
                "inventory search owns focus");
        sortKey(false);
        ctx.waitTicks(6);
        check(count(13) == 11 && count(15) == 3, "search did not sort");
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitTicks(2);
        on(core -> {
            var choice = core.choices().get(feature);
            core.saveAndApply(Map.of(feature, choice.withEnabled(false)));
        });
        sortKey(false);
        ctx.waitTicks(5);
        check(count(13) == 11 && count(15) == 3, "disabled sort");
        on(core -> {
            var choice = core.choices().get(feature);
            core.saveAndApply(Map.of(feature, choice.withEnabled(true)
                    .withSettings(choice.settings().with("player_1", true))));
        });
        ctx.waitTicks(3);
        sortKey(false);
        ctx.waitTicks(20);
        check(count(9) == 0 && count(10) == 14, "slot one protected");
        on(core -> {
            var choice = core.choices().get(feature);
            core.saveAndApply(Map.of(feature, choice.withSettings(choice.settings().with("player_1", false))));
        });
        // Real press on the compact sort control (SA3.2: inside the container's label row). Never a click or a drop.
        var center = ctx.computeOnClient(mc -> {
            for (var child : ClientEra.screen(mc).children()) {
                if (child instanceof net.minecraft.client.gui.components.AbstractButton b
                        && b.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                        && t.getKey().endsWith("inventory_sort.sort_player")
                        && unified.qol.core.era.EraWidgets.visible(b)) {
                    double scale = mc.getWindow().getGuiScale();
                    return new double[]{(b.getX() + 5) * scale, (b.getY() + 5) * scale};
                }
            }
            throw new AssertionError("player sort button missing");
        });
        ctx.getInput().setCursorPos(center[0], center[1]);
        ctx.waitTicks(1);
        ctx.getInput().pressMouse(LEFT);
        ctx.waitTicks(1);
        ctx.getInput().releaseMouse(LEFT);
        ctx.waitTicks(20);
        check(count(9) == 14 && count(36) == 2, "player merge and hotbar");
        synced(16);
        click(9, LEFT);
        sortKey(false);
        ctx.waitTicks(5);
        check(carried() == 14, "occupied cursor");
        ctx.getInput().setCursorPos(center[0], center[1]);
        ctx.waitTicks(1);
        ctx.getInput().pressMouse(LEFT);
        ctx.getInput().releaseMouse(LEFT);
        ctx.waitTicks(3);
        check(carried() == 14, "button cannot drop cursor");
        synced(16);
        click(14, LEFT);
        sortKey(false);
        ctx.waitTicks(1);
        close();
        openInventory();
        synced(16);
        clear();
        server.runCommand("item replace entity @a inventory.6 with dirt 4");
        openBlock("furnace", "{Items:[{Slot:1b,id:\"coal\",count:2}]}");
        sortKey(false);
        sortKey(true);
        ctx.waitTicks(10);
        check(count(9) == 4 && count(1) == 2, "specialized menu declined");
        synced(6);
        for (String kind : java.util.List.of("chest", "trapped_chest", "barrel", "shulker_box",
                "ender_chest", "double")) {
            clear();
            LOGGER.info("[inventory_sort] {}", kind);
            boolean ender = kind.equals("ender_chest");
            boolean twice = kind.equals("double");
            if (twice) server.runCommand("setblock 1 100 2 chest[facing=north]");
            if (ender) server.runCommand("item replace entity @a enderchest.4 with stone 7");
            openBlock(twice ? "chest[facing=north,type=left]" : kind,
                    ender ? "" : "{Items:[{Slot:4b,id:\"stone\",count:7}]}");
            check(menuSize() == (twice ? 90 : 63), "storage size " + kind);
            sortKey(true);
            ctx.waitTicks(12);
            check(count(0) == 7, "storage " + kind);
            synced(7);
            if (twice) shot("is1-double");
        }
        clear();
        openBlock("barrel", "{Items:[{Slot:4b,id:\"stone\",count:7},{Slot:5b,id:\"dirt\",count:2}]}");
        sortKey(true);
        ctx.waitTicks(1);
        server.runCommand("item replace block 0 100 2 container.8 with sand 3");
        ctx.waitTicks(15);
        check(count(8) == 3 && count(4) == 7 && carried() == 2, "correction cancels remaining clicks");
        synced(12);
        close();
    }

    private int menuSize() {
        return ctx.computeOnClient(mc -> menu(mc).slots.size());
    }

    private void sortKey(boolean shift) {
        sendKey(InputConstants.KEY_K, 'k', shift ? InputConstants.MOD_SHIFT : 0);
    }

    private void sendKey(int key, int code, int modifiers) {
        ctx.runOnClient(mc -> {
            var keyboard = (net.fabricmc.fabric.mixin.client.gametest.input.KeyboardHandlerAccessor) mc.keyboardHandler;
            var event = unified.test.era.TestEra.key(key, code, modifiers);
            keyboard.invokeKeyPress(mc.getWindow().handle(), com.mojang.blaze3d.platform.InputConstants.PRESS, event);
            keyboard.invokeKeyPress(mc.getWindow().handle(), com.mojang.blaze3d.platform.InputConstants.RELEASE, event);
        });
    }

    private void clear() {
        close();
        server.runCommand("clear @a");
        server.runCommand("setblock " + BLOCK + " air");
        ctx.waitTicks(2);
    }

    private void openInventory() {
        ctx.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
        ctx.waitForScreen(InventoryScreen.class);
        ctx.waitTicks(2);
        locateSlots();
    }

    private void openBlock(String block, String nbt) {
        server.runCommand("setblock " + BLOCK + " " + block + nbt);
        server.runCommand("tp @a 0.5 100 0.5 0 35");
        ctx.waitTicks(3);
        ctx.getInput().pressKey(o -> o.keyUse);
        ctx.waitFor(mc -> ClientEra.screen(mc) instanceof AbstractContainerScreen<?>);
        ctx.waitTicks(2);
        locateSlots();
    }

    private void close() {
        ctx.runOnClient(mc -> {
            if (ClientEra.screen(mc) != null) {
                ClientEra.screen(mc).onClose();
            }
        });
        ctx.waitTicks(2);
    }

    /** Finds each slot's center in GUI coordinates through the same lookup the gestures use. */
    private void locateSlots() {
        centers.clear();
        ctx.runOnClient(mc -> {
            var screen = (AbstractContainerScreen<?>) ClientEra.screen(mc);
            var accessor = (ContainerScreenSlotsAccessor) screen;
            Map<Integer, int[]> bounds = new HashMap<>();
            for (int x = 0; x < screen.width; x++) {
                for (int y = 0; y < screen.height; y++) {
                    Slot slot = SlotLookup.at(accessor, x + 0.5, y + 0.5);
                    if (slot != null) {
                        int px = x;
                        int py = y;
                        int[] b = bounds.computeIfAbsent(slot.index, i -> new int[] {px, py, px, py});
                        b[0] = Math.min(b[0], x);
                        b[1] = Math.min(b[1], y);
                        b[2] = Math.max(b[2], x);
                        b[3] = Math.max(b[3], y);
                    }
                }
            }
            bounds.forEach((i, b) -> centers.put(i, new double[] {(b[0] + b[2]) / 2.0 + 0.5,
                    (b[1] + b[3]) / 2.0 + 0.5}));
        });
    }

    private void moveTo(int slot) {
        double[] c = centers.get(slot);
        check(c != null, "slot " + slot + " on screen");
        double scale = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos(c[0] * scale, c[1] * scale);
        ctx.waitTicks(1);
        if (debugMoves-- > 0) {
            LOGGER.info("[mousetweaks] move to {} at {},{} scale {} → mouse {},{} window {}x{} screen {}x{}", slot,
                    c[0], c[1], scale, ctx.computeOnClient(mc -> mc.mouseHandler.xpos()),
                    ctx.computeOnClient(mc -> mc.mouseHandler.ypos()),
                    ctx.computeOnClient(mc -> mc.getWindow().getWidth()),
                    ctx.computeOnClient(mc -> mc.getWindow().getHeight()),
                    ctx.computeOnClient(mc -> ClientEra.screen(mc).width),
                    ctx.computeOnClient(mc -> ClientEra.screen(mc).height));
        }
    }

    private int debugMoves = 3;

    private void hold(int slot, int button) {
        moveTo(slot);
        ctx.getInput().holdMouse(button);
        ctx.waitTicks(1);
        // A real hand moves a little inside the pressed slot; vanilla's drag counts that slot only then.
        double[] c = centers.get(slot);
        double scale = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos((c[0] + 1) * scale, c[1] * scale);
        ctx.waitTicks(1);
    }

    /**
     * Fabric's test input always sends mouse presses without modifiers, so a Shift-click is sent through the same
     * MouseHandler.onButton path it uses, with the Shift modifier set.
     */
    private void shiftHold(int slot) {
        moveTo(slot);
        shiftButton(com.mojang.blaze3d.platform.InputConstants.PRESS);
        double[] c = centers.get(slot);
        double scale = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos((c[0] + 1) * scale, c[1] * scale);
        ctx.waitTicks(1);
    }

    private void shiftRelease() {
        shiftButton(com.mojang.blaze3d.platform.InputConstants.RELEASE);
        ctx.waitTicks(2);
    }

    private void shiftButton(int action) {
        ctx.runOnClient(mc -> ((net.fabricmc.fabric.mixin.client.gametest.input.MouseHandlerAccessor) mc.mouseHandler)
                .invokeOnButton(mc.getWindow().handle(), new net.minecraft.client.input.MouseButtonInfo(LEFT,
                        com.mojang.blaze3d.platform.InputConstants.MOD_SHIFT), action));
        ctx.waitTicks(1);
    }

    private void release(int button) {
        ctx.getInput().releaseMouse(button);
        ctx.waitTicks(2);
    }

    private void click(int slot, int button) {
        hold(slot, button);
        release(button);
    }

    private void scrollOver(int slot, double amount) {
        moveTo(slot);
        ctx.getInput().scroll(amount);
        ctx.waitTicks(2);
    }

    private AbstractContainerMenu menu(Minecraft mc) {
        return mc.player.containerMenu;
    }

    private int count(int slot) {
        return ctx.computeOnClient(mc -> menu(mc).getSlot(slot).getItem().getCount());
    }

    private ItemStack item(int slot) {
        return ctx.computeOnClient(mc -> menu(mc).getSlot(slot).getItem().copy());
    }

    private int carried() {
        return ctx.computeOnClient(mc -> menu(mc).getCarried().getCount());
    }

    private int countOf(String id) {
        return ctx.computeOnClient(mc -> menu(mc).slots.stream().filter(s -> s.getItem().getItem().toString()
                .contains(id)).mapToInt(s -> s.getItem().getCount()).sum());
    }

    /** Items in the open menu plus the cursor. */
    private int total() {
        return ctx.computeOnClient(mc -> menu(mc).slots.stream().mapToInt(s -> s.getItem().getCount()).sum()
                + menu(mc).getCarried().getCount());
    }

    /** MT-AC-10, MT-AC-11: totals unchanged, and the server's menu matches the client's slot by slot. */
    private void synced(int expectedTotal) {
        ctx.waitTicks(3);
        check(total() == expectedTotal, "item total " + expectedTotal + " → " + total());
        var authoritative = server.computeOnServer(s -> {
            var inventory = s.getPlayerList().getPlayers().getFirst().containerMenu;
            var stacks = new java.util.ArrayList<ItemStack>();
            for (Slot slot : inventory.slots) stacks.add(slot.getItem().copy());
            stacks.add(inventory.getCarried().copy());
            return stacks;
        });
        ctx.runOnClient(mc -> {
            var inventory = menu(mc);
            check(authoritative.size() == inventory.slots.size() + 1, "menu size agreement");
            for (Slot slot : inventory.slots) {
                check(ItemStack.matches(authoritative.get(slot.index), slot.getItem()), "slot " + slot.index);
            }
            check(ItemStack.matches(authoritative.getLast(), inventory.getCarried()), "cursor agreement");
        });
        String client = ctx.computeOnClient(mc -> describe(menu(mc)));
        String serverSide = server.computeOnServer(s -> {
            ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
            return describe(p.containerMenu);
        });
        check(client.equals(serverSide), "client and server agree:\nclient " + client + "\nserver " + serverSide);
        LOGGER.info("[mousetweaks] synced: {}", client);
    }

    private static String describe(AbstractContainerMenu menu) {
        StringBuilder out = new StringBuilder();
        for (Slot slot : menu.slots) {
            if (!slot.getItem().isEmpty()) {
                out.append(slot.index).append('=').append(slot.getItem().getCount()).append(' ')
                        .append(slot.getItem().getItem()).append("; ");
            }
        }
        return out.append("cursor=").append(menu.getCarried().getCount()).toString();
    }

    private void setSetting(String key, Object value) {
        on(core -> {
            var choice = core.choices().get(ID);
            core.saveAndApply(Map.of(ID, choice.withSettings(choice.settings().with(key, value))));
        });
        ctx.waitTicks(1);
    }

    private void setEnabled(boolean enabled) {
        on(core -> core.saveAndApply(Map.of(ID, core.choices().get(ID).withEnabled(enabled))));
        ctx.waitTicks(1);
    }

    private void on(Consumer<CoreRuntime> action) {
        ctx.runOnClient(mc -> action.accept(QolUnifiedClient.core()));
    }

    private void shot(String name) {
        ctx.takeScreenshot("mousetweaks-" + name);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
