package unified.qol.dev;

import unified.client.era.ClientEra;
import unified.qol.core.era.SlotLookup;
import unified.test.era.TestEra;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.mixin.client.gametest.input.KeyboardHandlerAccessor;
import net.fabricmc.fabric.mixin.client.gametest.input.MouseHandlerAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.HopperScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.qol.QolUnifiedClient;
import unified.qol.core.CoreRuntime;
import unified.qol.core.FeatureState;
import unified.qol.dev.mixin.CreativeScreenAccess;
import unified.qol.feature.inventorysearch.InventorySearchHolder;
import unified.qol.feature.inventorysearch.InventoryQuery;
import unified.qol.feature.inventorysearch.InventorySearchSession;
import unified.qol.feature.inventorysearch.InventorySearchSettings;
import unified.qol.feature.inventorysearch.ItemSearchFields;
import unified.qol.feature.inventorysearch.SearchFieldLayout;
import unified.qol.feature.inventorysearch.SlotMatches;
import unified.qol.mixin.ContainerScreenSlotsAccessor;

/**
 * Development-only client game test for Inventory Search (inventory-search-v1.md §11), in a disposable singleplayer
 * world inside {@code build/run-gametest-inventorysearch}. Keys are sent through the keyboard handler (with the Ctrl
 * modifier where needed), clicks and drags through the mouse handler, so Fabric's screen events and vanilla's own
 * handling run exactly as for a player. After every inventory interaction the client's menu is compared with the
 * server's.
 */
final class InventorySearchGameTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified_dev");
    private static final String ID = "inventory_search";
    private static final int LEFT = InputConstants.MOUSE_BUTTON_LEFT;
    private static final int RIGHT = InputConstants.MOUSE_BUTTON_RIGHT;
    private static final String BLOCK = "0 100 2";
    private static final String BLOCK2 = "1 100 2";

    private final ClientGameTestContext ctx;
    private TestServerContext server;
    private final Map<Integer, double[]> centers = new HashMap<>();

    InventorySearchGameTest(ClientGameTestContext ctx) {
        this.ctx = ctx;
    }

    void run() {
        on(core -> check(core.lifecycle().state(ID) == FeatureState.ACTIVE, "enabled by default"));
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            server = world.getServer();
            TestEra.waitForChunks(world);
            server.runCommand("gamemode survival @a");
            server.runCommand("difficulty peaceful");
            server.runCommand("gamerule randomTickSpeed 0");
            server.runCommand("fill -3 99 -3 3 99 5 stone");
            server.runCommand("fill -3 100 -3 3 103 5 air");
            server.runCommand("tp @a 0.5 100 0.5 0 35");
            guiScale(2);
            playerInventory();
            keysWhileFocused();
            escapeAndReset();
            recipeBook();
            singleChest();
            doubleChestAndPerformance();
            otherContainers();
            mouseTweaksWithActiveQuery();
            disabled();
            narrowScales();
            portuguese();
            unifiedMatching();
            independence();
            longQueries();
            nestedContainers();
            quantities();
        }
    }

    // ---- Scenarios ----

    /** Player inventory: field above the container, Ctrl+F, name / id / enchantment matches, frames and dimming. */
    private void playerInventory() {
        stockPlayer();
        openInventory();
        InventorySearchSession s = session();
        check(s != null && visible(), "field on the player inventory");
        aboveRow("player inventory");
        check(!matches().active(), "empty query: vanilla look");
        shot("01-inventory-empty");
        ctrlF();
        check(focused(), "Ctrl+F focuses the field");
        type("diamond");
        SlotMatches m = matches();
        check(m.count() == 1 && m.isMatch(9), "diamond finds the sword in slot 9, count " + m.count());
        check(m.isDimmed(36), "stone (hotbar) dimmed");
        check(!m.isDimmed(10 + 5), "an empty slot is not dimmed");
        shot("02-inventory-diamond");
        clearField();
        type("minecraft:diamond_sword");
        check(matches().count() == 1 && matches().isMatch(9), "id with namespace");
        clearField();
        type("MENDING");
        check(matches().count() == 1 && matches().isMatch(10), "stored enchantment on the book");
        clearField();
        type("sharpness");
        check(matches().isMatch(9), "enchantment on the sword");
        clearField();
        type("stone dirt");
        check(matches().count() == 0, "words are AND: no item is both");
        clearField();
    }

    /** E, Q, F, 1–9 and Backspace while the field has focus; a click on a slot gives the keyboard back. */
    private void keysWhileFocused() {
        int total = total();
        moveTo(36); // hover the stone so Q, F and 1 would act on it
        ctrlF();
        type("x");
        typeKey(InputConstants.KEY_E, 'e');
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc) instanceof InventoryScreen), "E types, the screen stays");
        typeKey(InputConstants.KEY_Q, 'q');
        typeKey(InputConstants.KEY_F, 'f');
        typeKey(InputConstants.KEY_1, '1');
        typeKey(InputConstants.KEY_1 + 4, '5');
        check(text().equals("xeqf15"), "every key typed text, was " + text());
        check(count(36) == 10, "Q dropped nothing");
        check(count(45) == 0, "F swapped nothing into the offhand");
        check(count(37) == 3, "1 and 5 swapped nothing with the hotbar");
        synced(total);
        key(InputConstants.KEY_BACKSPACE, 0);
        key(InputConstants.KEY_BACKSPACE, 0);
        check(text().equals("xeqf"), "Backspace edits, was " + text());
        clearField();
        type("stone");
        // A click on a slot unfocuses the field and is a normal vanilla click.
        click(36, LEFT);
        check(!focused(), "clicking a slot gives the keyboard back to the inventory");
        check(carried() == 10, "the click picked the stone up as usual");
        // BL-T1: a second press on the same slot within vanilla's 250 ms double-click window (MouseHandler
        // DOUBLE_CLICK_THRESHOLD_MS) is a "pick up all", not a put-back. Wait it out (8 ticks, 400 ms or more).
        ctx.waitTicks(8);
        click(36, LEFT);
        check(count(36) == 10 && carried() == 0, "and put it back");
        check(text().equals("stone") && matches().count() == 1, "the query stays");
        // Unfocused: vanilla keys work again (1 swaps the hovered stack with hotbar slot 1).
        moveTo(9);
        key(InputConstants.KEY_1, 0);
        check(item(36).getItem().toString().contains("diamond_sword"), "unfocused 1 swaps as vanilla");
        key(InputConstants.KEY_1, 0);
        check(item(9).getItem().toString().contains("diamond_sword"), "swapped back");
        synced(total);
    }

    /** Escape unfocuses first, then closes; the query is gone when the screen opens again. */
    private void escapeAndReset() {
        ctrlF();
        key(InputConstants.KEY_ESCAPE, 0);
        check(!focused() && ctx.computeOnClient(mc -> ClientEra.screen(mc) instanceof InventoryScreen),
                "first Escape only unfocuses");
        key(InputConstants.KEY_ESCAPE, 0);
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc) == null), "second Escape closes the inventory");
        openInventory();
        check(text().isEmpty() && !matches().active(), "the query resets when the screen closes");
        // E with the field not focused closes the inventory as in vanilla.
        key(InputConstants.KEY_E, 0);
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc) == null), "unfocused E closes the inventory");
    }

    /** The recipe book moves the container; the field follows it and never covers the book. */
    private void recipeBook() {
        openInventory();
        int leftBefore = leftPos();
        int[] button = ctx.computeOnClient(mc -> {
            for (var child : ClientEra.screen(mc).children()) {
                if (child instanceof ImageButton b) {
                    return new int[] {b.getX() + b.getWidth() / 2, b.getY() + b.getHeight() / 2};
                }
            }
            throw new AssertionError("recipe book button");
        });
        double scale = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos(button[0] * scale, button[1] * scale);
        ctx.waitTicks(1);
        ctx.getInput().pressMouse(LEFT); // a real click: Fabric's mouse events and the recipe book both see it
        ctx.waitTicks(3);
        check(leftPos() != leftBefore, "the recipe book moved the container");
        check(fieldX() >= leftPos(), "the field moved with it, right of the book: " + fieldX() + " ≥ " + leftPos());
        ctrlF();
        type("stone");
        shot("03-inventory-recipe-book");
        close();
    }

    /** Single chest: the field in the title row, focused with the mouse. */
    private void singleChest() {
        clear();
        openBlock("chest", "{Items:[{Slot:0b,id:\"stone\",count:10},{Slot:1b,id:\"dirt\",count:5},"
                + "{Slot:4b,id:\"diamond_sword\",count:1},{Slot:13b,id:\"stone\",count:3}]}");
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc) instanceof ContainerScreen), "chest screen");
        aboveRow("single chest");
        clickField();
        check(focused(), "a click on the field focuses it");
        type("stone");
        check(matches().count() == 2 && matches().isMatch(0) && matches().isMatch(13), "two stone stacks");
        check(matches().isDimmed(1) && matches().isDimmed(4), "dirt and sword dimmed");
        check(matches().totals().units() == 13, "chest units");
        breakdown("chest-en");
        moveTo(0);
        shot("04-chest-stone-tooltip");
        close();
    }

    /** Double chest (54 + 36 slots, all different items): placement, and indexing and matching times in game. */
    private void doubleChestAndPerformance() {
        clear();
        List<String> ids = List.of("stone", "dirt", "oak_log", "diamond", "iron_ingot", "gold_ingot", "coal",
                "redstone", "lapis_lazuli", "emerald", "bread", "apple", "torch", "oak_planks", "cobblestone",
                "sand", "gravel", "glass", "white_wool", "string", "bone", "arrow", "bow", "diamond_sword",
                "iron_pickaxe", "shield", "book", "paper", "sugar_cane", "wheat");
        StringBuilder items = new StringBuilder("{Items:[");
        for (int i = 0; i < 27; i++) {
            items.append("{Slot:").append(i).append("b,id:\"").append(ids.get(i % ids.size())).append("\",count:1},");
        }
        items.setLength(items.length() - 1);
        items.append("]}");
        StringBuilder items2 = new StringBuilder("{Items:[");
        for (int i = 0; i < 27; i++) {
            items2.append("{Slot:").append(i).append("b,id:\"").append(ids.get((i + 3) % ids.size()))
                    .append("\",count:1},");
        }
        items2.setLength(items2.length() - 1);
        items2.append("]}");
        for (int i = 0; i < 36; i++) {
            server.runCommand((i < 9 ? "item replace entity @a hotbar." + i : "item replace entity @a inventory."
                    + (i - 9)) + " with " + ids.get((i + 7) % ids.size()));
        }
        server.runCommand("setblock " + BLOCK2 + " chest[facing=north,type=right]" + items2);
        openBlock("chest[facing=north,type=left]", items.toString());
        int rows = ctx.computeOnClient(mc -> mc.player.containerMenu.slots.size());
        if (rows != 90) {
            close();
            server.runCommand("setblock " + BLOCK2 + " chest[facing=north,type=left]" + items2);
            openBlock("chest[facing=north,type=right]", items.toString());
            rows = ctx.computeOnClient(mc -> mc.player.containerMenu.slots.size());
        }
        check(rows == 90, "double chest: 54 + 36 slots, was " + rows);
        // The default 854×480 window at scale 2 (427×240): 9 px above, so the row collapses to the icon (MG2).
        check(topPos() == 9 && placement() == SearchFieldLayout.Placement.ICON && iconVisible() && !visible(),
                "double chest at 427×240: the search icon");
        ctrlF();
        check(visible() && focused() && fieldY() >= topPos() && fieldY() + 12 <= topPos() + 17,
                "Ctrl+F opens the field in the title row, above the slots");
        type("diamond");
        check(matches().count() >= 2, "diamond and diamond sword in several places: " + matches().count());
        shot("05-double-chest-diamond");
        if (System.getProperty("unified.acceptance.case") != null) {
            close();
            return;
        }

        // Indexing a cold index (every slot prepared) and matching changed queries, on the render thread.
        long[] times = ctx.computeOnClient(mc -> {
            List<Slot> slots = mc.player.containerMenu.slots;
            String lang = mc.getLanguageManager().getSelected();
            long[] index = new long[30];
            for (int r = 0; r < index.length; r++) {
                var cold = ItemSearchFields.newIndex(() -> true);
                long t0 = System.nanoTime();
                cold.refresh(slots.size(), lang, i -> {
                    ItemStack stack = slots.get(i).getItem();
                    return stack.isEmpty() ? null : stack;
                });
                index[r] = System.nanoTime() - t0;
            }
            var warm = ItemSearchFields.newIndex(() -> true);
            var matcher = ItemSearchFields.newMatcher();
            warm.refresh(slots.size(), lang, i -> slots.get(i).getItem().isEmpty() ? null : slots.get(i).getItem());
            long t1 = System.nanoTime();
            int unchanged = 300;
            for (int r = 0; r < unchanged; r++) {
                warm.refresh(slots.size(), lang, i -> slots.get(i).getItem().isEmpty() ? null : slots.get(i).getItem());
            }
            long tick = (System.nanoTime() - t1) / unchanged;
            String[] queries = {"stone", "diamond sword", "minecraft:oak", "ingot", "x"};
            long t2 = System.nanoTime();
            int runs = 1000;
            for (int r = 0; r < runs; r++) {
                var query = InventoryQuery.of(queries[r % queries.length] + (r % 2 == 0 ? "" : " x"));
                warm.matches(query, query.isEmpty(), matcher);
            }
            long match = (System.nanoTime() - t2) / runs;
            Arrays.sort(index);
            return new long[] {index[index.length / 2], index[0], tick, match, slots.size()};
        });
        LOGGER.info("[inventorysearch] performance, {} slots: cold index median {} µs (best {} µs); unchanged "
                + "per-tick refresh {} µs; query (fold + match) {} µs", times[4], times[0] / 1000.0,
                times[1] / 1000.0, times[2] / 1000.0, times[3] / 1000.0);
        check(times[0] < 5_000_000, "indexing 90 slots under 5 ms");
        check(times[2] < 500_000, "an unchanged refresh under 0.5 ms");
        close();
    }

    /** Barrel, Ender Chest, Shulker Box and hopper: each gets the field in its title row and searches. */
    private void otherContainers() {
        record Case(String block, String nbt, Class<?> screen, String query, int expected) {
        }
        clear();
        server.runCommand("item replace entity @a enderchest.0 with diamond 2");
        server.runCommand("item replace entity @a enderchest.5 with stone 2");
        var cases = List.of(
                new Case("barrel", "{Items:[{Slot:0b,id:\"stone\",count:4},{Slot:8b,id:\"dirt\",count:2}]}",
                        ContainerScreen.class, "dirt", 1),
                new Case("ender_chest", "", ContainerScreen.class, "diamond", 1),
                new Case("shulker_box", "{Items:[{Slot:0b,id:\"stone\",count:4},{Slot:26b,id:\"stone\",count:2}]}",
                        ShulkerBoxScreen.class, "stone", 2),
                new Case("hopper", "{Items:[{Slot:0b,id:\"stone\",count:4},{Slot:4b,id:\"apple\",count:2}]}",
                        HopperScreen.class, "apple", 1));
        for (Case c : cases) {
            clear();
            openBlock(c.block(), c.nbt());
            check(ctx.computeOnClient(mc -> c.screen().isInstance(ClientEra.screen(mc))), c.block() + " screen");
            aboveRow(c.block());
            ctrlF();
            type(c.query());
            check(matches().count() == c.expected(), c.block() + ": " + c.query() + " count " + matches().count());
            shot("06-" + c.block());
            close();
        }
    }

    /**
     * Inventory Mouse Tweaks and vanilla gestures with an active query (the field unfocused, as after a click):
     * right-drag, left-drag collect, Shift + drag, the wheel and vanilla's Shift + double-click all behave as without
     * a query, and the server agrees.
     */
    private void mouseTweaksWithActiveQuery() {
        // Right-drag: one item per visited slot.
        clear();
        server.runCommand("item replace entity @a hotbar.0 with stone 10");
        openBlock("chest", "{Items:[{Slot:20b,id:\"dirt\",count:1}]}");
        searchUnfocused("stone");
        int total = total();
        click(54, LEFT);
        hold(0, RIGHT);
        moveTo(1);
        moveTo(2);
        release(RIGHT);
        check(count(0) == 1 && count(1) == 1 && count(2) == 1 && carried() == 7, "right-drag: one per slot");
        check(matches().count() >= 3, "the matches follow the new stacks: " + matches().count());
        click(54, LEFT);
        synced(total);
        // Left-drag collect.
        click(0, LEFT);
        hold(1, LEFT);
        moveTo(2);
        release(LEFT);
        check(carried() == 3 && count(1) == 0 && count(2) == 0, "left-drag collects, cursor " + carried());
        click(54, LEFT);
        synced(total);
        // Shift + drag: quick-moves each visited chest stack.
        close();
        openBlock("chest", "{Items:[{Slot:0b,id:\"stone\",count:10},{Slot:1b,id:\"dirt\",count:5}]}");
        searchUnfocused("dirt");
        total = total();
        shiftHold(0);
        moveTo(1);
        shiftRelease();
        check(count(0) == 0 && count(1) == 0, "Shift + drag moved both stacks");
        synced(total);
        // Wheel: one item per notch into the chest.
        scrollOver(54, -2);
        check(countOf(0, 27, "stone") + countOf(0, 27, "dirt") == 2, "the wheel moved two items into the chest");
        synced(total);
        close();
        // Vanilla Shift + double-click with an item on the cursor moves every matching stack.
        clear();
        server.runCommand("item replace entity @a hotbar.8 with stone 1");
        openBlock("chest", "{Items:[{Slot:0b,id:\"stone\",count:10},{Slot:1b,id:\"stone\",count:20},"
                + "{Slot:2b,id:\"dirt\",count:7}]}");
        searchUnfocused("stone");
        total = total();
        click(62, LEFT);
        shiftDoubleClickSlot(1);
        check(count(0) == 0 && count(1) == 0 && count(2) == 7 && carried() == 1,
                "Shift + double-click moved all stone, dirt stayed");
        click(62, LEFT);
        synced(total);
        shot("07-mouse-tweaks-with-query");
        close();
    }

    /** Off: no field, no marks, vanilla keys; switched while a chest is open; on again without a restart. */
    private void disabled() {
        clear();
        server.runCommand("item replace entity @a hotbar.0 with stone 3");
        openBlock("chest", "{Items:[{Slot:0b,id:\"stone\",count:1}]}");
        ctrlF();
        type("stone");
        check(matches().active(), "searching before the switch");
        setEnabled(false);
        ctx.waitTicks(2);
        check(!visible() && !focused(), "switched off while open: the field disappears");
        moveTo(54);
        key(InputConstants.KEY_F, InputConstants.MOD_CONTROL);
        check(ctx.computeOnClient(mc -> mc.player.getOffhandItem().getCount()) == 3,
                "off: Ctrl+F reaches vanilla, whose offhand swap ignores Ctrl");
        shot("08-disabled");
        close();
        openBlock("chest", "{Items:[{Slot:0b,id:\"stone\",count:1}]}");
        check(!visible() && !iconVisible(), "off: no field on a new screen");
        key(InputConstants.KEY_E, 0);
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc) == null), "off: E closes as vanilla");
        setEnabled(true);
        openBlock("chest", "{Items:[{Slot:0b,id:\"stone\",count:1}]}");
        check(visible(), "on again without a restart");
        ctrlF();
        type("stone");
        check(matches().count() >= 1, "and it searches");
        close();
    }

    /**
     * Narrow layouts. Minecraft caps the GUI scale so the scaled screen is at least 320×240, where a double chest has
     * 9 px above it: a renamed double chest whose long title fills the row gets the search icon. A window smaller than
     * that (400×180 at scale 1) leaves the inventory no room above, so it collapses too.
     */
    private void narrowScales() {
        ctx.getInput().resizeWindow(854, 480);
        guiScale(4); // capped to 2: 427×240
        check(ctx.computeOnClient(mc -> mc.getWindow().getGuiScaledHeight()) == 240, "smallest auto height");
        clear();
        server.runCommand("setblock " + BLOCK2 + " chest[facing=north,type=right]");
        openBlock("chest[facing=north,type=left]", "{CustomName:\"Renamed storage chest for every spare block\","
                + "Items:[{Slot:0b,id:\"stone\",count:1},{Slot:20b,id:\"diamond\",count:1}]}");
        check(ctx.computeOnClient(mc -> mc.player.containerMenu.slots.size()) == 90, "double chest");
        check(!iconVisible() && !visible() && placement() == SearchFieldLayout.Placement.NONE,
                "9 px above and a long title: no safe place, no widget");
        shot("09-double-chest-long-title-none");
        ctrlF();
        check(visible() && focused(), "Ctrl+F opens the field on request in the free title row");
        check(fieldY() >= topPos() && fieldY() + 12 <= topPos() + 17, "the expanded field stays above the slots");
        type("diamond");
        check(matches().count() == 1, "and searches");
        key(InputConstants.KEY_ESCAPE, 0);
        check(visible() && !focused(), "a non-empty query keeps the field open after Escape");
        shot("10-double-chest-long-title-expanded");
        close();
        server.runCommand("setblock " + BLOCK2 + " air");

        ctx.getInput().resizeWindow(400, 180);
        guiScale(0);
        stockPlayer();
        openInventory();
        check(iconVisible() && !visible(), "inventory in a 400×180 window: the icon");
        shot("11-inventory-tiny-window-icon");
        ctrlF();
        type("dirt");
        check(matches().count() == 1 && matches().isMatch(37), "dirt found (matches " + matches().count()
                + ", slot 37 " + matches().isMatch(37) + ", text '" + text() + "', visible " + visible() + ", focused "
                + focused() + ", placement " + placement() + ", window " + ctx.computeOnClient(mc -> mc.getWindow().getGuiScaledWidth()
                + "x" + mc.getWindow().getGuiScaledHeight() + " @" + mc.getWindow().getGuiScale()) + ", screen focus "
                + ctx.computeOnClient(mc -> String.valueOf(ClientEra.screen(mc).getFocused())) + ", widgets "
                + ctx.computeOnClient(mc -> ClientEra.screen(mc).children().stream()
                        .filter(c -> c instanceof net.minecraft.client.gui.components.AbstractWidget)
                        .map(c -> (net.minecraft.client.gui.components.AbstractWidget) c)
                        .map(w -> w.getClass().getSimpleName() + "@" + w.getX() + "," + w.getY() + " " + w.getWidth()
                                + "x" + w.getHeight())
                        .toList()) + ")");
        shot("12-inventory-tiny-window-expanded");
        close();
        ctx.getInput().resizeWindow(1920, 1080);
        guiScale(3);
        doubleChestShot();
        guiScale(2);
        smallDoubleChestIcon();
        registeredObstacle();
    }

    /** Double chest at 427×240 with a short title: the row has no room, the title row's end is free → the icon. */
    private void smallDoubleChestIcon() {
        ctx.getInput().resizeWindow(854, 480);
        guiScale(2);
        clear();
        server.runCommand("setblock " + BLOCK2 + " chest[facing=north,type=right]");
        openBlock("chest[facing=north,type=left]", "{Items:[{Slot:0b,id:\"diamond\",count:1}]}");
        check(iconVisible() && !visible() && placement() == SearchFieldLayout.Placement.ICON, "collapsed: the icon");
        shot("15-double-chest-small-icon");
        close();
        server.runCommand("setblock " + BLOCK2 + " air");
        ctx.getInput().resizeWindow(1920, 1080);
        guiScale(2);
    }

    /**
     * A widget another mod registered in the row above the container (screen children are what MG2 detects): the
     * field ends before it, never over it.
     */
    private void registeredObstacle() {
        clear();
        openBlock("chest", "{Items:[{Slot:0b,id:\"stone\",count:1}]}");
        aboveRow("chest before the obstacle");
        int[] r = ctx.computeOnClient(mc -> {
            var screen = (AbstractContainerScreen<?>) ClientEra.screen(mc);
            var h = (InventorySearchHolder) screen;
            var b = net.minecraft.client.gui.components.Button.builder(
                    net.minecraft.network.chat.Component.literal("x"), x -> { })
                    .bounds(h.qolUnified$leftPos() + 176 - 30, h.qolUnified$topPos() - 14, 20, 12).build();
            net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(screen).add(b);
            return new int[] {b.getX(), b.getY()};
        });
        ctx.waitTicks(2);
        check(visible() && fieldX() + fieldWidth() <= r[0] - 2, "the field ends before the registered button");
        check(fieldY() + 12 <= topPos() - 2, "still above the container");
        shot("16-chest-registered-obstacle");
        close();
    }

    private void doubleChestShot() {
        clear();
        server.runCommand("setblock " + BLOCK2 + " chest[facing=north,type=right]{Items:[{Slot:3b,id:\"diamond\"}]}");
        openBlock("chest[facing=north,type=left]", "{Items:[{Slot:0b,id:\"stone\",count:1}]}");
        check(ctx.computeOnClient(mc -> mc.player.containerMenu.slots.size()) == 90, "double chest");
        aboveRow("double chest at 1920×1080 scale 3");
        ctrlF();
        type("diamond");
        shot("13-double-chest-1080p-scale3");
        close();
        server.runCommand("setblock " + BLOCK2 + " air");
    }

    /** pt_br: localized names and enchantments, accent-insensitive (`espada diamante`, `afiacao`). */
    private void portuguese() {
        language("pt_br");
        stockPlayer();
        openInventory();
        ctrlF();
        type("espada diamante");
        check(matches().count() == 1 && matches().isMatch(9), "espada diamante finds the Espada de Diamante");
        clearField();
        type("afiacao");
        check(matches().count() == 1 && matches().isMatch(9), "afiacao finds Afiação on the sword");
        clearField();
        type("remendo");
        check(matches().isMatch(10), "remendo finds the book's Remendo");
        shot("14-inventory-pt-br");
        close();
        language("en_us");
    }

    // ---- US2.1: Unified Search matching, structured queries, independence, field width ----

    /**
     * pt_br, player inventory (slot = inventory.N + 9): Unified Search's names, English, aliases and fuzzy fallback,
     * registry identifiers and tags (inventory-search-v1.md §4, revised by US2.1), then inventory changes during an
     * active query and the language and resource reloads.
     */
    private void unifiedMatching() {
        language("pt_br");
        close();
        server.runCommand("clear @a");
        String[] items = {"oak_log 4", "oak_planks 4", "flint_and_steel", "elytra", "diamond_pickaxe",
            "stripped_oak_log 2", "copper_ingot 3", "hopper"};
        for (int i = 0; i < items.length; i++) {
            server.runCommand("item replace entity @a inventory." + i + " with " + items[i]);
        }
        ctx.waitTicks(2);
        openInventory();
        String before = ctx.computeOnClient(mc -> describe(menu(mc)));
        ctrlF();
        expect("tronco", 9, 14);
        expect("oak log", 9, 14); // Stripped Oak Log has both words too
        expect("isqueiro", 11);
        expect("pederneira", 11);
        expect("picareta diamond", 13);
        expect("elitros", 12);
        expect("elyrta", 12); // fuzzy: nothing matches strongly
        expect("copper", 15); // strong: the Hopper, one edit away, is not added
        expect("hopper", 16);
        expect("minecraft:oak_log", 9, 14); // vanilla's identifier rule: path contains oak_log
        expect("minecraft:logs"); // an identifier query, not a tag query
        expect("minecraft:oak_lgo"); // strict: no fuzzy
        expect("#minecraft:logs", 9, 14); // planks, flint and steel, copper are not in the tag
        expect("#logs", 9, 14);
        shot("17-pt-br-tag-logs");
        expect("#minecraft:planks", 10);
        expect("#minecraft:lgos");
        check(ctx.computeOnClient(mc -> describe(menu(mc))).equals(before), "searching changed nothing in the menu");

        // Changes while "#minecraft:logs" is active: a new log, a removed log, a moved item.
        expect("#minecraft:logs", 9, 14);
        server.runCommand("item replace entity @a inventory.9 with birch_log");
        ctx.waitTicks(3);
        check(matches().isMatch(18) && matches().count() == 3, "a log added during the search is marked");
        server.runCommand("item replace entity @a inventory.0 with air");
        ctx.waitTicks(3);
        check(!matches().isMatch(9) && matches().count() == 2, "a removed log is no longer marked");
        clearField();
        type("elytra");
        check(matches().count() == 1 && matches().isMatch(12), "Élitros by its English name");
        server.runCommand("item replace entity @a inventory.10 from entity @p inventory.3");
        server.runCommand("item replace entity @a inventory.3 with air");
        ctx.waitTicks(3);
        check(matches().count() == 1 && matches().isMatch(19), "follows the moved item");

        // A resource reload (F3+T) with the query active: the slots are prepared again, nothing stale.
        var reload = ctx.computeOnClient(mc -> mc.reloadResourcePacks());
        ctx.waitFor(mc -> reload.isDone() && ClientEra.overlay(mc) == null, 1200);
        ctx.waitTicks(3);
        check(matches().count() == 1 && matches().isMatch(19), "after a resource reload");
        close();

        // English active: the pt_br alias and name are no longer searched; English is the game's own name.
        language("en_us");
        openInventory();
        ctrlF();
        expect("flint and steel", 11);
        expect("isqueiro");
        expect("pederneira");
        expect("eltyra", 19);
        close();
        language("pt_br");
        openInventory();
        ctrlF();
        expect("isqueiro", 11);
        close();
    }

    /**
     * The two features are independent (US2.1): Inventory Search keeps Unified matching with Unified Search off, and
     * Unified Search keeps the creative search with Inventory Search off.
     */
    private void independence() {
        setFeature("unified_search", false);
        openInventory();
        ctrlF();
        expect("isqueiro", 11);
        expect("oak planks", 10);
        expect("#minecraft:planks", 10);
        close();
        setFeature("unified_search", true);
        setEnabled(false);
        server.runCommand("gamemode creative @a");
        ctx.waitTicks(5);
        ctx.setScreen(() -> {
            Minecraft mc = Minecraft.getInstance();
            return new CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), false);
        });
        ctx.waitForScreen(CreativeModeInventoryScreen.class);
        ctx.runOnClient(mc -> ((CreativeScreenAccess) ClientEra.screen(mc)).qolDev$selectTab(CreativeModeTabs.searchTab()));
        ctx.waitTicks(2);
        ctx.runOnClient(mc -> {
            CreativeScreenAccess screen = (CreativeScreenAccess) ClientEra.screen(mc);
            screen.qolDev$searchBox().setValue("isqueiro");
            screen.qolDev$refreshSearchResults();
        });
        ctx.waitTicks(1);
        check(ctx.computeOnClient(mc -> ((CreativeModeInventoryScreen) ClientEra.screen(mc)).getMenu().items.stream()
                .anyMatch(stack -> stack.is(Items.FLINT_AND_STEEL))), "Inventory Search off: creative still Unified");
        close();
        server.runCommand("gamemode survival @a");
        setEnabled(true);
        ctx.waitTicks(5);
        openInventory();
        ctrlF();
        expect("isqueiro", 11);
        close();
    }

    /** US2.1 field width: long identifier and tag queries fit; narrower places scroll; resizing keeps the rules. */
    private void longQueries() {
        openInventory();
        aboveRow("player inventory, US2.1");
        ctrlF();
        for (String query : List.of("minecraft:oak_log", "#minecraft:logs", "minecraft:diamond_pickaxe")) {
            clearField();
            type(query);
            int needed = ctx.computeOnClient(mc -> mc.font.width(query));
            int inner = ctx.computeOnClient(mc -> ((EditBox) session().fieldWidget()).getInnerWidth());
            check(needed <= inner, query + " fits: " + needed + " <= " + inner);
        }
        shot("18-inventory-long-identifier");
        ctx.getInput().resizeWindow(1920, 1080);
        ctx.waitTicks(3);
        aboveRow("after resizing to 1920x1080");
        check(text().equals("minecraft:diamond_pickaxe"), "the query survives the resize");
        ctx.getInput().resizeWindow(854, 480);
        ctx.waitTicks(3);
        aboveRow("after resizing back");
        close();
        for (String block : List.of("chest", "shulker_box")) {
            openBlock(block, "{Items:[{Slot:0b,id:\"oak_log\",count:1}]}");
            aboveRow(block);
            ctrlF();
            type("#minecraft:logs");
            check(matches().count() >= 1 && matches().isMatch(0), block + ": tag query finds the log");
            shot("19-" + block + "-tag");
            close();
        }
        // The double chest has no room above at 854×480: the field opens in the title row, beside "Large Chest".
        server.runCommand("setblock " + BLOCK2 + " chest[facing=north,type=right]");
        openBlock("chest[facing=north,type=left]", "{Items:[{Slot:0b,id:\"oak_log\",count:1}]}");
        if (ctx.computeOnClient(mc -> mc.player.containerMenu.slots.size()) != 90) {
            close();
            server.runCommand("setblock " + BLOCK2 + " chest[facing=north,type=left]");
            openBlock("chest[facing=north,type=right]", "{Items:[{Slot:0b,id:\"oak_log\",count:1}]}");
        }
        check(ctx.computeOnClient(mc -> mc.player.containerMenu.slots.size()) == 90, "a double chest");
        check(placement() == SearchFieldLayout.Placement.ICON, "no room above: the icon, as before");
        ctrlF();
        type("minecraft:diamond_pickaxe");
        int titleEnd = ctx.computeOnClient(mc -> {
            var holder = (InventorySearchHolder) ClientEra.screen(mc);
            return holder.qolUnified$leftPos() + holder.qolUnified$titleLabelX() + mc.font.width(ClientEra.screen(mc).getTitle());
        });
        check(visible() && fieldX() >= titleEnd && fieldWidth() > 88,
                "beside the title and wider than before: x " + fieldX() + " width " + fieldWidth());
        check(text().equals("minecraft:diamond_pickaxe"), "a longer query than the field scrolls, nothing is cut off");
        shot("20-double-chest-long-query-scrolls");
        close();
        server.runCommand("setblock " + BLOCK2 + " air");
        server.runCommand("setblock " + BLOCK + " air");
    }

    /** An item stack in command syntax. */
    private static String stack(String id) {
        return "{id:\"minecraft:" + id + "\",count:1}";
    }

    /** A bundle stack holding {@code inner} stacks, in command syntax. */
    private static String bundleStack(String... inner) {
        return "{id:\"minecraft:bundle\",count:1,components:{\"minecraft:bundle_contents\":["
                + String.join(",", inner) + "]}}";
    }

    /** A bundle item argument holding {@code inner} stacks. */
    private static String bundle(String... inner) {
        return "bundle[bundle_contents=[" + String.join(",", inner) + "]]";
    }

    /** A shulker box item argument holding {@code inner} stacks in slots 0, 1, ... */
    private static String shulker(String... inner) {
        StringBuilder b = new StringBuilder("shulker_box[container=[");
        for (int i = 0; i < inner.length; i++) {
            b.append(i == 0 ? "" : ",").append("{slot:").append(i).append(",item:").append(inner[i]).append('}');
        }
        return b.append("]]").toString();
    }

    /** {@code n} bundles, each inside the previous one, with an elytra in the innermost: the elytra is at depth n. */
    private static String chain(int n) {
        String inner = stack("elytra");
        for (int i = 1; i < n; i++) {
            inner = bundleStack(inner);
        }
        return bundle(inner);
    }

    private void setNested(boolean enabled) {
        on(core -> {
            var choice = core.choices().get(ID);
            core.saveAndApply(Map.of(ID, choice.withSettings(choice.settings()
                    .with(InventorySearchSettings.SEARCH_INSIDE_CONTAINERS, enabled))));
        });
        ctx.waitTicks(2);
        on(core -> check(core.choices().get(ID).settings().getBoolean(InventorySearchSettings.SEARCH_INSIDE_CONTAINERS)
                == enabled, "search inside containers " + enabled));
    }

    /** Checks the query's marks: pairs of (slot, depth), depth 0 direct; nothing else matches. */
    private void expectDepths(String query, int... slotDepth) {
        expect(query, java.util.stream.IntStream.range(0, slotDepth.length / 2).map(i -> slotDepth[2 * i]).toArray());
        SlotMatches m = matches();
        for (int i = 0; i < slotDepth.length; i += 2) {
            int slot = slotDepth[i];
            int depth = slotDepth[i + 1];
            check(depth == 0 ? m.isDirect(slot) : !m.isDirect(slot) && m.nestedDepth(slot) == depth,
                    "'" + query + "' slot " + slot + " at depth " + depth + "; direct " + m.isDirect(slot)
                            + ", nested " + m.nestedDepth(slot));
        }
    }

    /**
     * US2.2: items inside shulker boxes and bundles, nested bundles included, are searched with the same rules; a slot
     * matching only through its contents gets the turquoise frame and the smallest depth; direct matches win; the
     * count is matching visible slots; content changes, the setting and Shulker Preview's switch behave as specified.
     */
    private void nestedContainers() {
        check(ctx.computeOnClient(mc -> mc.getLanguageManager().getSelected()).equals("pt_br"), "still pt_br");
        close();
        server.runCommand("clear @a");
        String[] items = {
            "oak_log", // 9: direct only
            shulker(stack("flint_and_steel"), stack("oak_planks"), stack("elytra")), // 10
            bundle(stack("diamond_pickaxe"), stack("copper_ingot")), // 11
            chain(2), // 12: a bundle in a bundle; elytra at depth 2
            shulker(bundleStack(stack("elytra")), stack("elytra"), stack("bundle")), // 13: elytra at depths 2 and 1
            "hopper", // 14
            chain(20), // 15: elytra at depth 20, past the limit
        };
        for (int i = 0; i < items.length; i++) {
            server.runCommand("item replace entity @a inventory." + i + " with " + items[i]);
        }
        ctx.waitTicks(3);
        openInventory();
        String before = ctx.computeOnClient(mc -> describe(menu(mc)));
        ctrlF();
        expectDepths("tronco", 9, 0);
        expectDepths("isqueiro", 10, 1); // historical alias inside a shulker box
        expectDepths("oak planks", 10, 1); // English name under pt_br
        expectDepths("#minecraft:planks", 10, 1); // nested tag
        expectDepths("minecraft:copper_ingot", 11, 1); // nested identifier
        expectDepths("picareta diamond", 11, 1); // mixed languages
        expectDepths("elitros", 10, 1, 12, 2, 13, 1); // depth 20 in slot 15 is past the limit
        shot("21-nested-depths");
        expectDepths("trouxa", 11, 0, 12, 0, 13, 1, 15, 0); // a bundle that holds a bundle is still a direct match
        shot("22-nested-direct-wins");
        expectDepths("copper", 11, 1); // a strong nested match: the Hopper's fuzzy match is suppressed
        expectDepths("elyrta", 10, 1, 12, 2, 13, 1); // nothing strong: the fuzzy fallback reaches nested items
        check(matches().count() == 3, "count: matching visible slots");
        check(matches().totals().partial() && matches().totals().units() == 4, "partial fuzzy result");
        breakdown("partial-pt");
        expectDepths("zzzzzzzz");
        check(matches().totals().partial() && matches().totals().units() == 0, "qualified zero");
        breakdown("partial-zero");
        check(ctx.computeOnClient(mc -> describe(menu(mc))).equals(before), "searching changed nothing in the menu");

        // Contents changed, same item id and count: results follow.
        expectDepths("elitros", 10, 1, 12, 2, 13, 1);
        server.runCommand("item replace entity @a inventory.1 with " + shulker(stack("flint_and_steel")));
        ctx.waitTicks(3);
        check(!matches().isMatch(10) && matches().count() == 2, "a shulker box's changed contents refresh results");
        server.runCommand("item replace entity @a inventory.1 with "
                + shulker(stack("flint_and_steel"), stack("oak_planks"), stack("elytra")));
        ctx.waitTicks(3);
        check(matches().isMatch(10) && matches().nestedDepth(10) == 1, "and back");

        // The setting: off is US2.1's direct search, applied to the open screen at once.
        setNested(false);
        check(matches().count() == 0, "nested search off: no elytra is visible");
        expectDepths("trouxa", 11, 0, 12, 0, 15, 0);
        setNested(true);
        expectDepths("trouxa", 11, 0, 12, 0, 13, 1, 15, 0);

        // Shulker Preview off does not turn nested search off.
        setFeature("shulker_preview", false);
        expectDepths("isqueiro", 10, 1);
        setFeature("shulker_preview", true);
        close();

        // Inside a chest: a bundle in its first slot.
        openBlock("chest", "{Items:[{Slot:0b,id:\"bundle\",count:1,components:{\"minecraft:bundle_contents\":["
                + stack("elytra") + "]}}]}");
        ctrlF();
        type("elitros");
        check(matches().isMatch(0) && matches().nestedDepth(0) == 1, "a bundle in a chest");
        shot("23-chest-bundle");
        close();
        server.runCommand("setblock " + BLOCK + " air");
        server.runCommand("clear @a");
    }

    private void expect(String query, int... slots) {
        clearField();
        type(query);
        SlotMatches m = matches();
        StringBuilder found = new StringBuilder();
        for (int i = 0; i < 46; i++) {
            if (m.isMatch(i)) {
                found.append(i).append(' ');
            }
        }
        LOGGER.info("[inventorysearch] '{}': {}", query, found.toString().strip());
        check(m.count() == slots.length, "'" + query + "': " + slots.length + " slots expected, found " + found);
        for (int slot : slots) {
            check(m.isMatch(slot), "'" + query + "' marks slot " + slot + "; found " + found);
        }
    }

    private void setFeature(String id, boolean enabled) {
        on(core -> core.saveAndApply(Map.of(id, core.choices().get(id).withEnabled(enabled))));
        ctx.waitTicks(1);
        on(core -> check((core.lifecycle().state(id) == FeatureState.ACTIVE) == enabled, id + " " + enabled));
    }

    // ---- Search helpers ----
    private void breakdown(String label) {
        double scale = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos((fieldX() + fieldWidth() - 7) * scale, (fieldY() + 6) * scale);
        ctx.waitTicks(4);
        shot("breakdown-" + label);
    }

    private void preview(int slot, boolean searching, String label) {
        moveTo(slot);
        ctx.waitTicks(3);
        var image = ctx.computeOnClient(mc -> menu(mc).getSlot(slot).getItem().getTooltipImage().orElseThrow());
        check(image instanceof unified.qol.feature.shulkerpreview.ShulkerTooltip box
                && box.full() == searching && (box.search() != null) == searching, "preview " + label);
        shot("preview-" + label);
    }

    private void quantities() {
        ctx.runOnClient(mc -> {
            var box = new ItemStack(Items.SHULKER_BOX);
            var slots = net.minecraft.core.NonNullList.withSize(28, ItemStack.EMPTY);
            slots.set(27, new ItemStack(Items.DIAMOND, 64));
            box.set(net.minecraft.core.component.DataComponents.CONTAINER,
                    net.minecraft.world.item.component.ItemContainerContents.fromItems(slots));
            var index = ItemSearchFields.newIndex(() -> true);
            index.refresh(1, "pt_br", i -> box);
            var totals = index.matches(InventoryQuery.of("minecraft:diamond"), false,
                    ItemSearchFields.newMatcher()).totals();
            check(totals.partial() && totals.units() == 0, "out-of-grid contents must qualify zero");
        });
        clear();
        guiScale(2);
        String diamonds = stack("diamond").replace("count:1", "count:64");
        server.runCommand("item replace entity @a inventory.0 with diamond 32");
        server.runCommand("item replace entity @a inventory.1 with " + shulker(diamonds));
        server.runCommand("item replace entity @a inventory.2 with " + shulker(diamonds, diamonds));
        ctx.waitTicks(4);
        openInventory();
        searchUnfocused("diamond");
        var result = matches();
        check(result.totals().equals(new SlotMatches.Totals(32, 192, 4, 2, false))
                && result.totals().units() == 224 && result.count() == 3
                && result.inside(10) == 64 && result.inside(11) == 128, "224 units " + result.totals());
        breakdown("224-pt");
        preview(11, true, "128");
        long prepared = session().index().getPreparedCount();
        server.runCommand("item replace entity @a inventory.0 with diamond 17");
        ctx.waitTicks(4);
        check(matches().totals().units() == 209 && session().index().getPreparedCount() == prepared,
                "count-only change reuses metadata");
        server.runCommand("item replace entity @a inventory.2 with "
                + shulker(diamonds, bundleStack(stack("diamond")), stack("dirt")).replace("slot:1", "slot:13"));
        ctx.waitTicks(4);
        check(matches().inside(11) == 65 && matches().branchDepth(11, 0) == 0
                && matches().branchDepth(11, 1) == -1 && matches().branchDepth(11, 2) == 1,
                "gaps, direct, dimmed and bundle");
        preview(11, true, "sparse-bundle");
        server.runCommand("item replace entity @a inventory.2 with "
                + shulker(diamonds, bundleStack(stack("diamond").replace("count:1", "count:7")), stack("dirt")));
        ctx.waitTicks(4);
        check(matches().inside(11) == 71 && matches().totals().units() == 152, "changed bundle content");
        setNested(false);
        check(matches().totals().units() == 17 && !matches().totals().partial(), "visible scope");
        preview(11, false, "nested-off");
        setNested(true);
        setFeature("shulker_preview", false);
        check(matches().totals().units() == 152, "count independent of preview");
        setFeature("shulker_preview", true);
        setEnabled(false);
        preview(11, false, "search-off");
        setEnabled(true);
        ctx.waitTicks(3);
        preview(11, true, "restored");
        guiScale(1);
        locateSlots();
        check(matches().totals().units() == 152, "resized");
        preview(11, true, "scale-one");
        ctrlF();
        clearField();
        key(InputConstants.KEY_RETURN, 0);
        check(!matches().active(), "no counter after clearing");
        preview(11, false, "cleared");
        close();
        guiScale(2);
        openInventory();
        check(!matches().active(), "no search on reopen");
        close();
    }


    private InventorySearchSession session() {
        return ctx.computeOnClient(mc -> ClientEra.screen(mc) instanceof InventorySearchHolder h
                ? h.qolUnified$searchSession() : null);
    }

    private SlotMatches matches() {
        return ctx.computeOnClient(mc -> ((InventorySearchHolder) ClientEra.screen(mc)).qolUnified$searchSession()
                .matches());
    }

    private boolean visible() {
        return ctx.computeOnClient(mc -> session().fieldVisible());
    }

    private boolean iconVisible() {
        return ctx.computeOnClient(mc -> session().iconVisible());
    }

    private boolean focused() {
        return ctx.computeOnClient(mc -> session().focused());
    }

    private String text() {
        return ctx.computeOnClient(mc -> session().text());
    }

    private int fieldX() {
        return ctx.computeOnClient(mc -> session().fieldWidget().getX());
    }

    private int fieldY() {
        return ctx.computeOnClient(mc -> session().fieldWidget().getY());
    }

    private int leftPos() {
        return ctx.computeOnClient(mc -> ((InventorySearchHolder) ClientEra.screen(mc)).qolUnified$leftPos());
    }

    private SearchFieldLayout.Placement placement() {
        return ctx.computeOnClient(mc -> session().placement());
    }

    private int fieldWidth() {
        return ctx.computeOnClient(mc -> session().fieldWidget().getWidth());
    }

    private int topPos() {
        return ctx.computeOnClient(mc -> ((InventorySearchHolder) ClientEra.screen(mc)).qolUnified$topPos());
    }

    /** MG2: the field sits in the coordinator's row directly above the container, right-aligned with the slots. */
    private void aboveRow(String what) {
        int top = topPos();
        int y = fieldY();
        check(visible(), what + ": field shown");
        check(placement() == SearchFieldLayout.Placement.ROW, what + ": in the coordinator's row");
        check(y + 12 + 2 == top, what + ": directly above the container, y " + y + " top " + top);
        int left = ctx.computeOnClient(mc -> ((InventorySearchHolder) ClientEra.screen(mc)).qolUnified$leftPos());
        check(fieldX() + fieldWidth() == left + 176 - 7, what + ": right-aligned with the slot columns");
        // US2.1: the row's whole free width; without obstacles, the slot columns.
        check(fieldX() == left + 7 && fieldWidth() == 162, what + ": spans the slot columns, width " + fieldWidth());
    }

    private void searchUnfocused(String query) {
        ctrlF();
        type(query);
        key(InputConstants.KEY_RETURN, 0);
        check(!focused() && matches().active(), "query active, field unfocused");
    }

    private void ctrlF() {
        key(InputConstants.KEY_F, InputConstants.MOD_CONTROL);
    }

    private void clickField() {
        AbstractWidget field = ctx.computeOnClient(mc -> session().fieldWidget());
        double scale = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        int[] at = ctx.computeOnClient(mc -> new int[] {field.getX() + 10, field.getY() + 6});
        ctx.getInput().setCursorPos(at[0] * scale, at[1] * scale);
        ctx.waitTicks(1);
        ctx.getInput().pressMouse(LEFT);
        ctx.waitTicks(1);
    }

    private void type(String text) {
        ctx.getInput().typeChars(text);
        ctx.waitTicks(1);
    }

    private void clearField() {
        int n = text().length();
        for (int i = 0; i < n; i++) {
            key(InputConstants.KEY_BACKSPACE, 0);
        }
        check(text().isEmpty(), "field cleared");
    }

    /** A real keystroke: the key press, then its character, as the window delivers them. */
    private void typeKey(int key, char c) {
        key(key, 0);
        ctx.getInput().typeChar(c);
        ctx.waitTicks(1);
    }

    /** A plain key press and release, through Fabric's test input (real scancode and keycode). */
    private void key(int key, int modifiers) {
        if (modifiers == 0) {
            ctx.getInput().pressKey(key);
            ctx.waitTicks(1);
            return;
        }
        // Fabric's test input sends no modifiers, so a Ctrl chord goes through the keyboard handler directly.
        int keycode = key == InputConstants.KEY_F ? 'f' : 0;
        ctx.runOnClient(mc -> {
            var keyboard = (KeyboardHandlerAccessor) mc.keyboardHandler;
            long window = mc.getWindow().handle();
            keyboard.invokeKeyPress(window, InputConstants.PRESS, TestEra.key(key, keycode, modifiers));
            keyboard.invokeKeyPress(window, InputConstants.RELEASE, TestEra.key(key, keycode, modifiers));
        });
        ctx.waitTicks(1);
    }

    private void guiScale(int scale) {
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(scale);
            mc.resizeGui();
        });
        ctx.waitTicks(3);
    }

    private void language(String code) {
        ctx.runOnClient(mc -> {
            mc.options.languageCode = code;
            mc.getLanguageManager().setSelected(code);
        });
        java.util.concurrent.CompletableFuture<Void> reload = ctx.computeOnClient(mc -> mc.reloadResourcePacks());
        ctx.waitFor(mc -> reload.isDone() && ClientEra.overlay(mc) == null, 1200);
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> mc.getLanguageManager().getSelected()).equals(code), "language " + code);
    }

    private void stockPlayer() {
        close();
        server.runCommand("clear @a");
        server.runCommand("item replace entity @a hotbar.0 with stone 10");
        server.runCommand("item replace entity @a hotbar.1 with dirt 3");
        server.runCommand("item replace entity @a inventory.0 with diamond_sword[enchantments={\"minecraft:sharpness\":5}]");
        server.runCommand("item replace entity @a inventory.1 with enchanted_book[stored_enchantments={\"minecraft:mending\":1}]");
        ctx.waitTicks(2);
    }

    // ---- Inventory helpers (same mechanics as the Mouse Tweaks game test) ----

    private void clear() {
        close();
        server.runCommand("clear @a");
        server.runCommand("setblock " + BLOCK + " air");
        server.runCommand("setblock " + BLOCK2 + " air");
        ctx.waitTicks(2);
    }

    private void close() {
        ctx.runOnClient(mc -> {
            if (ClientEra.screen(mc) != null) {
                ClientEra.screen(mc).onClose();
            }
        });
        ctx.waitTicks(2);
    }

    private void openInventory() {
        close();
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
        ctx.waitTicks(3);
        locateSlots();
    }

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
    }

    private void hold(int slot, int button) {
        moveTo(slot);
        ctx.getInput().holdMouse(button);
        ctx.waitTicks(1);
        double[] c = centers.get(slot);
        double scale = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos((c[0] + 1) * scale, c[1] * scale);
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

    private void shiftHold(int slot) {
        moveTo(slot);
        shiftButton(InputConstants.PRESS);
        double[] c = centers.get(slot);
        double scale = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos((c[0] + 1) * scale, c[1] * scale);
        ctx.waitTicks(1);
    }

    private void shiftRelease() {
        shiftButton(InputConstants.RELEASE);
        ctx.waitTicks(2);
    }

    private void shiftDoubleClickSlot(int slot) {
        moveTo(slot);
        shiftButton(InputConstants.PRESS);
        shiftButton(InputConstants.RELEASE);
        shiftButton(InputConstants.PRESS);
        shiftButton(InputConstants.RELEASE);
        ctx.waitTicks(3);
    }

    private void shiftButton(int action) {
        ctx.runOnClient(mc -> ((MouseHandlerAccessor) mc.mouseHandler).invokeOnButton(mc.getWindow().handle(),
                new MouseButtonInfo(LEFT, InputConstants.MOD_SHIFT), action));
        ctx.waitTicks(1);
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

    private int countOf(int from, int to, String id) {
        return ctx.computeOnClient(mc -> menu(mc).slots.subList(from, to).stream()
                .filter(s -> s.getItem().getItem().toString().contains(id)).mapToInt(s -> s.getItem().getCount())
                .sum());
    }

    private int total() {
        return ctx.computeOnClient(mc -> menu(mc).slots.stream().mapToInt(s -> s.getItem().getCount()).sum()
                + menu(mc).getCarried().getCount());
    }

    private void synced(int expectedTotal) {
        ctx.waitTicks(3);
        check(total() == expectedTotal, "item total " + expectedTotal + " → " + total());
        String client = ctx.computeOnClient(mc -> describe(menu(mc)));
        String serverSide = server.computeOnServer(s -> {
            ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
            return describe(p.containerMenu);
        });
        check(client.equals(serverSide), "client and server agree:\nclient " + client + "\nserver " + serverSide);
    }

    private static String describe(AbstractContainerMenu menu) {
        var out = new ArrayList<String>();
        for (Slot slot : menu.slots) {
            if (!slot.getItem().isEmpty()) {
                out.add(slot.index + "=" + slot.getItem().getCount() + " " + slot.getItem().getItem());
            }
        }
        return String.join("; ", out) + " cursor=" + menu.getCarried().getCount();
    }

    private void setEnabled(boolean enabled) {
        on(core -> core.saveAndApply(Map.of(ID, core.choices().get(ID).withEnabled(enabled))));
        ctx.waitTicks(1);
    }

    private void on(Consumer<CoreRuntime> action) {
        ctx.runOnClient(mc -> action.accept(QolUnifiedClient.core()));
    }

    private void shot(String name) {
        ctx.takeScreenshot("inventorysearch-" + name);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
