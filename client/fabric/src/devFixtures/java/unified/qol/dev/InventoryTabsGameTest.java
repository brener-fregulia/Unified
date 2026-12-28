package unified.qol.dev;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.client.HeldKeys;
import unified.client.era.ClientEra;
import unified.qol.QolUnifiedClient;
import unified.qol.core.CoreRuntime;
import unified.qol.core.FeatureState;
import unified.qol.core.era.EraWidgets;
import unified.qol.core.gui.ContainerViews;
import unified.qol.feature.inventorysearch.InventorySearchHolder;
import unified.qol.feature.inventorytabs.InventoryTabsHooks;
import unified.qol.feature.inventorytabs.InventoryTabsSession;
import unified.qol.feature.inventorytabs.TabButton;
import unified.qol.feature.inventorytabs.TabLayout;
import unified.qol.feature.shulkeraccess.ShulkerAccessClient;
import unified.protocol.shulker.ShulkerAmount;
import unified.protocol.shulker.ShulkerOp;
import unified.qol.feature.shulkeraccess.ShulkerAccessHooks;
import java.nio.file.Path;
import net.minecraft.world.inventory.ContainerInput;
import unified.qol.core.era.SlotLookup;
import unified.qol.mixin.ContainerScreenLayoutAccessor;
import unified.qol.mixin.ContainerScreenSlotsAccessor;
import unified.qol.mixin.ContainerScreenTabsAccessor;
import unified.qol.mixin.ContainerViewGeometryAccessor;
import unified.test.era.TestEra;

/**
 * Inventory Tabs SA3.1 and SA3.2 on the integrated host (inventory-tabs-v1.md SA3.1, SA3.2, AT2-TABS): the parent
 * first, one tab per Shulker Box stored in the parent in storage order, none for the player's own boxes; a box shown in
 * place of the parent's grid with every parent slot hidden from input; the quick-access button; Escape; source removal
 * and replacement; Inventory Search's stable parent total and box marks; a double chest with 54 boxes, paging and the
 * compact 27-cell layout; Shulker Access operations through the view with exact authoritative conservation; GUI
 * scales, a container texture resource pack, Portuguese and the experimental gate. Where Lithium backs a hopper-fed
 * chest the view stays read-only and nothing is written.
 *
 * <p>SA3.2 regressions (the PO's reports): real Shift + drag across the shown cells, read-only and writable, with
 * Inventory Mouse Tweaks on; a geometric swipe over {@code menu.slots} like the inventory mod that leaked items on a
 * Paper server; every container input addressed straight at hidden slots; a raw click packet. None may change the
 * hidden parent: every check compares the authoritative server state and the click packets actually sent. Shift + click
 * insertion from the hotbar and the main inventory, extraction, full, partial and refused insertion, consecutive
 * clicks, a full resynchronization and tab switches keep the selected box shown on every frame.
 */
final class InventoryTabsGameTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified_dev");
    private static final String ID = "inventory_tabs";
    private static final int LEFT = InputConstants.MOUSE_BUTTON_LEFT;
    private static final BlockPos CHEST = new BlockPos(0, 100, 2);
    private static final BlockPos DOUBLE_L = new BlockPos(-3, 100, 2);
    private static final BlockPos ENDER = new BlockPos(6, 100, 2);
    private static final BlockPos DOUBLE_R = new BlockPos(-2, 100, 2);
    private static final BlockPos BARREL = new BlockPos(2, 100, 2);
    private static final BlockPos HOPPER_CHEST = new BlockPos(4, 100, 2);
    private static final BlockPos FULL_CHEST = new BlockPos(8, 100, 2);
    /** SA3.3: Mouse Tweaks gestures (an empty box and a nearly full one), titles, availability. */
    private static final BlockPos MT_CHEST = new BlockPos(10, 100, 2);
    private static final BlockPos TRAPPED = new BlockPos(12, 100, 2);
    private static final BlockPos NAMED = new BlockPos(14, 100, 2);
    private static final BlockPos NO_BOX = new BlockPos(16, 100, 2);
    private static final String SWORD_BOX = "minecraft:red_shulker_box[custom_name=\"Tools\",container=["
            + "{slot:0,item:{id:\"minecraft:diamond_sword\",count:1}},{slot:4,item:{id:\"minecraft:dirt\",count:7}}]]";
    private static final String STONE_BOX = "minecraft:blue_shulker_box[container=[{slot:0,item:{id:\"minecraft:stone\","
            + "count:5}}]]";
    /** 26 cells of dirt and 60 cobblestone: 4 more cobblestone fit, then nothing (partial, then refused). */
    private static final String NEARLY_FULL_BOX = nearlyFull();
    private static final String PACK = "unified-sa32-container-pack";
    private static final String TITLE_PACK = "unified-sa33-blank-titles";

    private static String nearlyFull() {
        StringBuilder b = new StringBuilder("minecraft:lime_shulker_box[container=[");
        for (int i = 0; i < 26; i++) b.append("{slot:").append(i).append(",item:{id:\"minecraft:dirt\",count:64}},");
        return b.append("{slot:26,item:{id:\"minecraft:cobblestone\",count:60}}]]").toString();
    }

    private final ClientGameTestContext ctx;
    private TestServerContext server;

    InventoryTabsGameTest(ClientGameTestContext ctx) {
        this.ctx = ctx;
    }

    void run() {
        experimentalGate();
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            server = world.getServer();
            TestEra.waitForChunks(world);
            cmd("gamemode survival @a");
            cmd("difficulty peaceful");
            cmd(TestEra.gameRule("random_tick_speed", 0));
            cmd("fill -6 99 -6 18 99 12 stone");
            cmd("fill -6 100 -6 18 104 12 air");
            build();
            ctx.getInput().resizeWindow(1920, 1080);
            guiScale(2);
            ctx.runOnClient(mc -> FrameWatch.install());
            order();
            hiddenParentSlots();
            parentUnchanged();
            availability();
            titles();
            leakage(false);
            operations();
            leakage(true);
            heldPress(false);
            heldPress(true);
            selectionConsistency();
            mouseTweaks();
            transfers();
            parity();
            quickAccess();
            escapeAndSwitch();
            removalAndReplacement();
            search();
            doubleChest();
            barrelAndEnder();
            sorting();
            lithium();
            smallScreens();
            resourcePack();
            blankTitles();
            portuguese();
        }
    }

    /**
     * SA3.3 with the real InventoryProfilesNext loaded (pinned test-only copy, tests/acceptance/compatibility-mods.json):
     * the PO's reproduction, Shift + left drag across a shown box and the inventory, then IPN's own sort and move
     * actions while the box is shown. The hidden parent stays exactly unchanged and every item is conserved.
     */
    void runIpn() {
        check(net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("inventoryprofilesnext"),
                "InventoryProfilesNext is loaded");
        ctx.runOnClient(mc -> setGate(true));
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            server = world.getServer();
            TestEra.waitForChunks(world);
            cmd("gamemode survival @a");
            cmd("difficulty peaceful");
            cmd("fill -6 99 -6 18 99 12 stone");
            cmd("fill -6 100 -6 18 104 12 air");
            build();
            ctx.getInput().resizeWindow(1920, 1080);
            guiScale(2);
            openByHand(0);
            check(session().shown(), "tabs shown with InventoryProfilesNext loaded");
            selectTab(2);
            ctx.runOnClient(mc -> {
                ContainerViews.resetForDevelopment();
                ShulkerAccessHooks.resetGesturesForDevelopment();
            });
            var before = totals();
            var parent = parentSlots();
            // The PO's reproduction (IPN's swipe), pressed on a cell, then from player slots across the cells.
            dragAcross(cell(0), cells(), true, LEFT);
            dragAcross(slotCenter(emptyInventorySlot()), cells(), true, LEFT);
            dragAcross(slotCenter(inventorySlotOf(net.minecraft.world.item.Items.ANDESITE)),
                    List.of(slotCenter(inventorySlotOf(net.minecraft.world.item.Items.COBBLESTONE)), cell(13), cell(14)),
                    true, LEFT);
            shot("ipn-swipe");
            // IPN's own actions while the box is shown: sort (container and player) and move matching stacks.
            for (String action : List.of("sort", "sortPlayer", "moveMatch", "moveMatchToPlayer")) {
                String result = ctx.computeOnClient(mc -> ipn(action, mc.player.containerMenu));
                LOGGER.info("[inventorytabs] InventoryProfilesNext {} with a box shown: {}", action, result);
                ctx.waitTicks(30);
                idle();
            }
            long dropped = ctx.computeOnClient(mc -> ContainerViews.blockedInputsForDevelopment());
            long refusedPackets = ctx.computeOnClient(mc -> ContainerViews.blockedPacketsForDevelopment());
            long[] counters = ctx.computeOnClient(mc -> ShulkerAccessHooks.gestureCountersForDevelopment());
            var clicks = ctx.computeOnClient(mc -> ContainerViews.sentClicksForDevelopment());
            LOGGER.info("[inventorytabs] InventoryProfilesNext: {} inputs dropped, {} packets refused, gestures sent {} "
                    + "skipped {} stopped {}; click packets while shown: {}", dropped, refusedPackets, counters[0],
                    counters[1], counters[2], clicks);
            for (String line : clicks) {
                String[] parts = line.split(" ");
                int slot = Integer.parseInt(parts[1]);
                check(line.endsWith("BLOCKED") || slot >= 27 || slot < 0, "IPN: no click packet for a hidden slot: "
                        + line);
            }
            var now = parentSlots();
            for (int i = 0; i < parent.size(); i++) {
                if (i == 2) {
                    check(now.get(2).startsWith("minecraft:red_shulker_boxx1{minecraft:custom_name=>literal{Tools}"),
                            "IPN: the shown box stays in its slot: " + now.get(2));
                    continue;
                }
                check(parent.get(i).equals(now.get(i)), "IPN: hidden parent slot " + i + " exactly unchanged: "
                        + parent.get(i) + " / " + now.get(i));
            }
            check(before.equals(totals()), "IPN: every item conserved: " + before + " / " + totals());
            check(viewSlot() == 2, "IPN: the box stays shown");
            shot("ipn-after");
            close();
        }
    }

    /** One of InventoryProfilesNext's own inventory actions, called on its public singleton (client thread). */
    private static String ipn(String action, net.minecraft.world.inventory.AbstractContainerMenu menu) {
        try {
            Class<?> actions = Class.forName("org.anti_ad.mc.ipnext.inventory.GeneralInventoryActions");
            Object instance = actions.getField("INSTANCE").get(null);
            switch (action) {
                case "sort" -> actions.getMethod("doSort", net.minecraft.world.inventory.AbstractContainerMenu.class,
                        boolean.class, boolean.class).invoke(instance, menu, false, false);
                case "sortPlayer" -> actions.getMethod("doSort", net.minecraft.world.inventory.AbstractContainerMenu.class,
                        boolean.class, boolean.class).invoke(instance, menu, true, false);
                case "moveMatch" -> actions.getMethod("doMoveMatch", boolean.class, boolean.class)
                        .invoke(instance, false, false);
                case "moveMatchToPlayer" -> actions.getMethod("doMoveMatch", boolean.class, boolean.class)
                        .invoke(instance, true, false);
                default -> throw new IllegalArgumentException(action);
            }
            return "called";
        } catch (ReflectiveOperationException e) {
            return "not callable: " + e;
        }
    }

    // ---- World ----

    private void build() {
        cmd("setblock " + at(CHEST) + " chest[facing=north]");
        cmd("item replace block " + at(CHEST) + " container.0 with minecraft:stone 10");
        cmd("item replace block " + at(CHEST) + " container.2 with " + SWORD_BOX);
        cmd("item replace block " + at(CHEST) + " container.5 with " + STONE_BOX);
        cmd("item replace block " + at(CHEST) + " container.13 with minecraft:shulker_box");
        cmd("clear @a");
        cmd("give @a minecraft:flint 6");
        cmd("item replace entity @a inventory.3 with " + STONE_BOX); // the player's own box: never a tab
        cmd("item replace entity @a inventory.0 with minecraft:apple 3");
        cmd("item replace entity @a inventory.10 with minecraft:andesite 20");
        cmd("item replace entity @a hotbar.5 with minecraft:cobblestone 16");
        cmd("setblock " + at(FULL_CHEST) + " chest[facing=north]");
        cmd("item replace block " + at(FULL_CHEST) + " container.4 with " + NEARLY_FULL_BOX);
        cmd("setblock " + at(MT_CHEST) + " chest[facing=north]");
        cmd("item replace block " + at(MT_CHEST) + " container.1 with minecraft:shulker_box");
        cmd("item replace block " + at(MT_CHEST) + " container.3 with " + NEARLY_FULL_BOX);
        cmd("setblock " + at(TRAPPED) + " trapped_chest[facing=north]");
        cmd("item replace block " + at(TRAPPED) + " container.0 with minecraft:shulker_box");
        cmd("setblock " + at(NAMED) + " chest[facing=north]{CustomName:{text:\"My Storage\",color:\"gold\"}}");
        cmd("item replace block " + at(NAMED) + " container.0 with minecraft:shulker_box");
        cmd("setblock " + at(NO_BOX) + " chest[facing=north]");
        cmd("item replace block " + at(NO_BOX) + " container.0 with minecraft:stone 3");
        home(0);
    }

    /** At the origin, looking at the chest at x. */
    private void home(int x) {
        cmd("tp @a " + (x + 0.5) + " 100 0.5 0 35");
        ctx.waitTicks(3);
    }

    // ---- Scenarios ----

    /** Parent first, then the parent's boxes in storage order; the player's own box gets none. */
    private void order() {
        openByHand(0);
        InventoryTabsSession s = session();
        check(s.shown(), "tabs shown for a chest holding boxes");
        check(s.boxes().stream().map(InventoryTabsSession.BoxTab::slot).toList().equals(List.of(2, 5, 13)),
                "box tabs in storage order, no player box: " + s.boxes());
        TabButton parent = s.parentButton();
        check(parent.isSelected() && parent.slot() == -1, "the parent tab is first and selected");
        for (TabButton b : s.visibleButtons()) {
            check(b.getX() > parent.getX(), "the parent stays first");
        }
        String name = ctx.computeOnClient(mc -> session(mc).visibleButtons().get(0).getMessage().getString());
        check(name.equals("Tools"), "a box tab carries its custom name: " + name);
        noOverlap("chest");
        shot("parent");
        close();
    }

    /**
     * Hidden parent slots are inactive, out of every screen and draw nothing; the view shows exactly 27 cells; hotbar,
     * drop and offhand keys and the wheel over the cells do nothing.
     */
    private void hiddenParentSlots() {
        openByHand(0);
        selectTab(5);
        check(ctx.computeOnClient(mc -> {
            var menu = (ChestMenu) mc.player.containerMenu;
            for (int i = 0; i < 27; i++) {
                Slot s = menu.getSlot(i);
                if (s.isActive() || s.x > -1000 || s.y > -1000) return false;
            }
            return menu.getSlot(27).isActive(); // the player's inventory stays usable
        }), "every parent slot inactive and out of the screen, the player's inventory active");
        check(ctx.computeOnClient(mc -> {
            var screen = (AbstractContainerScreen<?>) ClientEra.screen(mc);
            for (int i = 0; i < 27; i++) {
                int[] c = ContainerViews.cellCenter(screen, i);
                if (SlotLookup.at((ContainerScreenSlotsAccessor) screen, c[0], c[1]) != null) return false;
            }
            return true;
        }), "no slot under any shown cell (hit testing)");
        var before = totals();
        var parent = parentSlots();
        hover(cell(0));
        idle(); // the view's first observation is in flight right after the tab opened; a key waits like a click
        // SA3.5: the swap keys over a cell swap with the box (each pressed twice: there and back), never a hidden slot.
        for (int i = 0; i < 2; i++) {
            ctx.getInput().pressKey(InputConstants.KEY_1);
            idle();
            LOGGER.info("hidden parent: number key {} -> {}", i, outcome());
        }
        ctx.getInput().pressKey(o -> o.keyDrop);
        for (int i = 0; i < 2; i++) {
            ctx.getInput().pressKey(o -> o.keySwapOffhand);
            idle();
            LOGGER.info("hidden parent: offhand key {} -> {}", i, outcome());
        }
        check(viewSlot() == 5, "the swap keys keep the box shown: " + viewSlot());
        // A refusal that names a cell or player slot (detail SLOT) never refuses the box itself: the view stays under
        // the pointer, so the wheel below still never reaches the parent behind it.
        int refusing = ctx.computeOnClient(mc -> {
            var menu = mc.player.containerMenu;
            var inner = net.minecraft.core.NonNullList.withSize(27, ItemStack.EMPTY);
            menu.getSlot(5).getItem().getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY)
                    .copyInto(inner);
            ItemStack first = inner.get(0);
            for (int i = 27; i < menu.slots.size(); i++) {
                ItemStack it = menu.getSlot(i).getItem();
                if (!first.isEmpty() && !it.isEmpty() && !ItemStack.isSameItemSameComponents(first, it)) return i;
            }
            return -1;
        });
        if (refusing >= 0) {
            ctx.runOnClient(mc -> ShulkerAccessClient.act(ShulkerAccessClient.observe(5, ShulkerOp.QUICK_MOVE_OUT, 0,
                    refusing, ShulkerAmount.ONE)));
            idle();
            LOGGER.info("hidden parent: single transfer onto a different item -> {}", outcome());
            check(outcome().startsWith("REFUSED") && viewSlot() == 5,
                    "a SLOT refusal keeps the box shown: " + outcome() + " view " + viewSlot());
        }
        ctx.getInput().scroll(1);
        ctx.waitTicks(4);
        check(viewSlot() == 5, "the wheel keeps the box shown: " + viewSlot());
        var after = totals();
        var parentAfter = parentSlots();
        check(parent.equals(parentAfter), "no key or wheel reached a hidden slot: " + parent + " -> " + parentAfter);
        check(before.equals(after), "items conserved: " + before + " -> " + after);
        shot("view");
        close();
    }

    /** The parent's own grid stays vanilla's: a click takes and puts back, Shift + click moves both ways. */
    private void parentUnchanged() {
        openByHand(0);
        var before = totals();
        click(slotCenter(0));
        idle();
        check(serverCarried().is(net.minecraft.world.item.Items.STONE) && serverCarried().getCount() == 10,
                "a vanilla click on the parent takes its stack");
        click(slotCenter(0));
        idle();
        ctx.getInput().holdShift();
        click(slotCenter(inventorySlotOf(net.minecraft.world.item.Items.FLINT)));
        idle();
        check(chestHas(CHEST, net.minecraft.world.item.Items.FLINT), "a vanilla Shift + click moves into the parent: "
                + parentSlots() + " flint " + inventoryCount(net.minecraft.world.item.Items.FLINT) + " carried "
                + serverCarried() + " screen " + ctx.computeOnClient(mc -> String.valueOf(ClientEra.screen(mc))) + " view "
                + ctx.computeOnClient(mc -> ClientEra.screen(mc) instanceof AbstractContainerScreen<?> sc
                        ? String.valueOf(ContainerViews.active(sc)) : "-")
                + " blocked " + ctx.computeOnClient(mc -> ContainerViews.blockedInputsForDevelopment()));
        int flint = -1;
        for (int i = 0; i < 27 && flint < 0; i++) if (parentItem(i).is(net.minecraft.world.item.Items.FLINT)) flint = i;
        click(slotCenter(flint));
        idle();
        ctx.getInput().releaseShift();
        check(before.equals(totals()) && !chestHas(CHEST, net.minecraft.world.item.Items.FLINT)
                && parentItem(0).getCount() == 10, "parent interactions unchanged and conserved");
        close();
    }

    /**
     * The PO's leak (SA3.2): with a box shown, no input reaches the hidden parent. Real Shift + left drag across the
     * cells and from a player slot across them (Inventory Mouse Tweaks on), right drag, double-click, a geometric
     * swipe over {@code menu.slots} that clicks whatever lies under the path, every container input addressed straight
     * at hidden slots, and a raw click packet. Read-only (Shulker Access off) and writable.
     */
    private void leakage(boolean writable) {
        String mode = writable ? "writable" : "read-only";
        if (!writable) {
            // Production hides tabs without interactive access (SA3.3); the read-only fallbacks stay and are tested.
            ctx.runOnClient(mc -> ContainerViews.presentWithoutAccessForDevelopment(true));
            setFeature("shulker_access", false);
        }
        // Mouse Tweaks' own gestures are carried out by Shulker Access since SA3.3 (tested in mouseTweaks()); here
        // only what must never reach the parent runs.
        if (writable) setFeature("mouse_tweaks", false);
        openByHand(0);
        selectTab(2);
        ctx.runOnClient(mc -> ContainerViews.resetForDevelopment());
        var before = totals();
        var parent = parentSlots();
        var box = boxItem(2, 0);
        // Shift + left drag pressed on a cell, across every cell.
        dragAcross(cell(0), cells(), true, LEFT);
        // Shift + left drag from an empty player slot across the cells (Mouse Tweaks' Shift + drag).
        dragAcross(slotCenter(emptyInventorySlot()), cells(), true, LEFT);
        // Right drag with a stack on the cursor would distribute it: the player's apples across the cells.
        click(slotCenter(inventorySlotOf(net.minecraft.world.item.Items.APPLE)));
        idle();
        dragAcross(cell(13), cells(), false, InputConstants.MOUSE_BUTTON_RIGHT);
        check(serverCarried().is(net.minecraft.world.item.Items.APPLE) || writable,
                mode + ": nothing of the cursor stack went anywhere");
        if (!serverCarried().isEmpty()) {
            click(slotCenter(emptyInventorySlot()));
            idle();
        }
        // Double-click (and Shift + double-click) on a player stack: vanilla's collect-all would reach every slot.
        int[] apple = slotCenter(inventorySlotOf(net.minecraft.world.item.Items.APPLE));
        click(apple);
        click(apple);
        idle();
        ctx.getInput().holdShift();
        click(apple);
        click(apple);
        ctx.getInput().releaseShift();
        idle();
        if (!serverCarried().isEmpty()) {
            click(slotCenter(emptyInventorySlot()));
            idle();
        }
        // The inventory mod's swipe: every slot whose rectangle lies under the path is quick-moved.
        int found = geometricSwipe(cells());
        check(found == 0, mode + ": a geometric swipe finds no hidden slot under the cells (" + found + ")");
        // Inputs addressed straight at hidden slots (a mod holding old positions or indexes).
        int sent = hiddenInputs();
        long blocked = ctx.computeOnClient(mc -> ContainerViews.blockedInputsForDevelopment());
        check(blocked >= sent, mode + ": every hidden-slot input dropped before prediction: " + blocked + "/" + sent);
        boolean packetRefused = ctx.computeOnClient(mc -> {
            var menu = mc.player.containerMenu;
            long was = ContainerViews.blockedPacketsForDevelopment();
            mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundContainerClickPacket(
                    menu.containerId, menu.getStateId(), (short) 0, (byte) 0, ContainerInput.QUICK_MOVE,
                    it.unimi.dsi.fastutil.ints.Int2ObjectMaps.emptyMap(), net.minecraft.network.HashedStack.EMPTY));
            return ContainerViews.blockedPacketsForDevelopment() == was + 1;
        });
        check(packetRefused, mode + ": a raw click packet for a hidden slot is not sent");
        ctx.waitTicks(10);
        var sentClicks = ctx.computeOnClient(mc -> ContainerViews.sentClicksForDevelopment());
        LOGGER.info("[inventorytabs] {} leakage: {} inputs dropped, click packets while shown: {}", mode, blocked,
                sentClicks);
        for (String line : sentClicks) {
            String[] parts = line.split(" ");
            int slot = Integer.parseInt(parts[1]);
            check(line.endsWith("BLOCKED") || slot >= 27 || slot < 0,
                    mode + ": no click packet sent for a hidden slot: " + line);
            check(line.endsWith("BLOCKED") || !parts[0].equals("QUICK_MOVE") && !parts[0].equals("PICKUP_ALL"),
                    mode + ": no quick move or collect-all sent: " + line);
        }
        // Writable: Shulker Access may move stacks between the shown box (parent slot 2) and the player; every other
        // parent slot, and the box's identity, must be exactly what they were.
        var now = parentSlots();
        for (int i = 0; i < parent.size(); i++) {
            if (writable && i == 2) {
                check(now.get(2).startsWith("minecraft:red_shulker_boxx1{minecraft:custom_name=>literal{Tools}"),
                        "writable: the shown box itself stays in its slot: " + now.get(2));
                continue;
            }
            check(parent.get(i).equals(now.get(i)), mode + ": hidden parent slot " + i + " exactly unchanged: "
                    + parent.get(i) + " / " + now.get(i));
        }
        check(before.equals(totals()), mode + ": every item conserved: " + before + " / " + totals());
        if (writable) {
            // Put back what a supported Shulker Access gesture moved out, in the box's original cells.
            ctx.getInput().holdShift();
            for (var item : List.of(net.minecraft.world.item.Items.DIAMOND_SWORD, net.minecraft.world.item.Items.DIRT)) {
                if (!boxContains(2, item)) {
                    click(slotCenter(inventorySlotOf(item)));
                    idle();
                }
            }
            // And take out what a supported quick move put in (the apples Shift + clicked above).
            for (int guard = 0; guard < 8 && boxContains(2, net.minecraft.world.item.Items.APPLE); guard++) {
                click(cell(boxCell(2, net.minecraft.world.item.Items.APPLE)));
                idle();
            }
            ctx.getInput().releaseShift();
            check(!boxContains(2, net.minecraft.world.item.Items.APPLE)
                    && inventoryCount(net.minecraft.world.item.Items.APPLE) == 3, "writable: the apples are back");
            check(boxItem(2, 0).is(net.minecraft.world.item.Items.DIAMOND_SWORD) && boxItem(2, 4).getCount() == 7
                    || boxContains(2, net.minecraft.world.item.Items.DIAMOND_SWORD)
                    && boxContains(2, net.minecraft.world.item.Items.DIRT), "writable: the box restored: "
                    + java.util.stream.IntStream.range(0, 27).mapToObj(i -> boxItem(2, i)).filter(i -> !i.isEmpty()).toList()
                    + ", player: sword " + inventoryCount(net.minecraft.world.item.Items.DIAMOND_SWORD) + ", dirt "
                    + inventoryCount(net.minecraft.world.item.Items.DIRT) + ", carried " + serverCarried() + ", last "
                    + outcome());
            reorder(2, net.minecraft.world.item.Items.DIAMOND_SWORD, 0);
            reorder(2, net.minecraft.world.item.Items.DIRT, 4);
        }
        if (!writable) {
            check(ItemStack.matches(box, boxItem(2, 0)), "read-only: the shown box is unchanged");
            check(ctx.computeOnClient(mc -> ContainerViews.noticeForDevelopment()) != null
                    || ctx.computeOnClient(mc -> ContainerViews.blockedInputsForDevelopment()) > 0,
                    "read-only: refusals are explained by the lock");
            hover(cell(0));
            shot("read-only-lock");
        }
        check(viewSlot() == 2, mode + ": the box stays shown");
        close();
        if (!writable) {
            setFeature("shulker_access", true);
            ctx.runOnClient(mc -> ContainerViews.presentWithoutAccessForDevelopment(false));
        }
        if (writable) setFeature("mouse_tweaks", true);
    }

    /**
     * FORGE-003, the client's half: a press the view leaves to vanilla (here right, Mouse Tweaks off) with a stack on the
     * cursor clicks on its release. While the button is held, ticks pass and the client asks for a new token; the
     * release then changes the menu without a new state id. That token is for the menu before the release: it must be
     * dropped, so the next Shulker Access click works at once. {@code late}: its answer arrives only after the release.
     */
    private void heldPress(boolean late) {
        String mode = late ? "held press, late answer" : "held press";
        int right = InputConstants.MOUSE_BUTTON_RIGHT;
        setFeature("mouse_tweaks", false);
        openByHand(0);
        selectTab(2);
        var before = totals();
        // Three apples: a right click takes two, the next leaves one, and the held press places the last.
        hover(slotCenter(inventorySlotOf(net.minecraft.world.item.Items.APPLE)));
        ctx.runOnClient(mc -> {
            button(mc, right, true);
            button(mc, right, false);
        });
        idle();
        hover(slotCenter(emptyInventorySlot()));
        ctx.runOnClient(mc -> {
            button(mc, right, true);
            button(mc, right, false);
        });
        idle();
        check(serverCarried().getCount() == 1, mode + ": one apple on the cursor: " + serverCarried());
        hover(slotCenter(emptyInventorySlot()));
        if (late) ctx.runOnClient(mc -> ShulkerAccessClient.holdAnswersForDevelopment(true));
        ctx.runOnClient(mc -> button(mc, right, true));
        ctx.waitTicks(6);
        check(ctx.computeOnClient(mc -> late ? ShulkerAccessClient.busy()
                : ShulkerAccessClient.hasTokenForDevelopment(2)), mode + ": a token was asked for while held");
        ctx.runOnClient(mc -> button(mc, right, false));
        if (late) {
            ctx.waitTicks(4);
            ctx.runOnClient(mc -> ShulkerAccessClient.releaseAnswersForDevelopment());
        }
        idle();
        check(serverCarried().isEmpty(), mode + ": the release placed the apple");
        ctx.runOnClient(mc -> ShulkerAccessClient.resetForDevelopment());
        ctx.getInput().holdShift();
        click(slotCenter(inventorySlotOf(net.minecraft.world.item.Items.COBBLESTONE)));
        idle();
        check(boxContains(2, net.minecraft.world.item.Items.COBBLESTONE), mode + ": the first click works; "
                + outcome());
        click(cell(boxCell(2, net.minecraft.world.item.Items.COBBLESTONE)));
        idle();
        ctx.getInput().releaseShift();
        check(!boxContains(2, net.minecraft.world.item.Items.COBBLESTONE), mode + ": and back; " + outcome());
        check(before.equals(totals()), mode + ": every item conserved: " + before + " / " + totals());
        close();
        cmd("clear @a minecraft:apple"); // one stack again for the steps after this one
        cmd("give @a minecraft:apple 3");
        setFeature("mouse_tweaks", true);
    }

    /**
     * The PO's second report (SA3.2): Shift + click insertion from the hotbar and the main inventory, extraction, full,
     * partial and refused insertion, consecutive clicks, a full resynchronization and tab switches. The selected box
     * stays shown and its tab selected on every frame; the parent's grid never appears in between.
     */
    private void selectionConsistency() {
        openByHand(0);
        selectTab(2);
        var before = totals();
        ctx.runOnClient(mc -> FrameWatch.reset());
        watch(2);
        ctx.getInput().holdShift();
        click(slotCenter(inventorySlotOf(net.minecraft.world.item.Items.COBBLESTONE))); // from the hotbar
        idle();
        check(boxContains(2, net.minecraft.world.item.Items.COBBLESTONE), "Shift + click from the hotbar; "
                + outcome());
        for (int i = 1; i <= 3; i++) shot("selection-frame-" + i);
        click(slotCenter(inventorySlotOf(net.minecraft.world.item.Items.ANDESITE))); // from the main inventory
        idle();
        check(boxContains(2, net.minecraft.world.item.Items.ANDESITE), "Shift + click from the main inventory; "
                + outcome());
        int cobble = boxCell(2, net.minecraft.world.item.Items.COBBLESTONE);
        click(cell(cobble)); // extraction into the player's inventory
        idle();
        check(!boxContains(2, net.minecraft.world.item.Items.COBBLESTONE), "Shift + click extraction; " + outcome());
        // Consecutive clicks without waiting: one request at a time, the others are consumed, nothing is lost.
        int andesite = boxCell(2, net.minecraft.world.item.Items.ANDESITE);
        click(cell(andesite));
        click(slotCenter(inventorySlotOf(net.minecraft.world.item.Items.COBBLESTONE)));
        click(slotCenter(inventorySlotOf(net.minecraft.world.item.Items.APPLE)));
        idle();
        ctx.waitTicks(10);
        ctx.getInput().releaseShift();
        check(before.equals(totals()), "consecutive clicks conserved every item");
        // A full resynchronization of the menu (every stack a new object): the same box stays shown.
        server.runOnServer(sv -> player(sv).containerMenu.sendAllDataToRemote());
        ctx.waitTicks(10);
        check(viewSlot() == 2, "a full resynchronization keeps the box shown");
        // Switching tabs during normal interaction.
        unwatch();
        selectTab(5);
        watch(5);
        ctx.waitTicks(5);
        unwatch();
        selectTab(2);
        watch(2);
        ctx.waitTicks(5);
        int[] frames = unwatch();
        LOGGER.info("[inventorytabs] selection consistency: {} frames, {} wrong (insertions, resync, switches)",
                frames[0], frames[1]);
        check(frames[0] > 100 && frames[1] == 0, "the selected box was shown and its tab selected on every frame: "
                + frames[1] + " wrong of " + frames[0]);
        // Clean up: everything that went into the box comes back out.
        ctx.getInput().holdShift();
        for (var item : List.of(net.minecraft.world.item.Items.ANDESITE, net.minecraft.world.item.Items.COBBLESTONE,
                net.minecraft.world.item.Items.APPLE)) {
            while (boxContains(2, item)) {
                click(cell(boxCell(2, item)));
                idle();
            }
        }
        ctx.getInput().releaseShift();
        close();
        // Full, partial and refused insertion into a nearly full box.
        openByHand(8);
        selectTab(4);
        var full = totals();
        ctx.runOnClient(mc -> FrameWatch.reset());
        watch(4);
        ctx.getInput().holdShift();
        click(slotCenter(inventorySlotOf(net.minecraft.world.item.Items.COBBLESTONE)));
        idle();
        check(boxItem(4, 26).getCount() == 64 && inventoryCount(net.minecraft.world.item.Items.COBBLESTONE) == 12,
                "partial insertion: 4 fit, 12 stay; " + outcome());
        click(slotCenter(inventorySlotOf(net.minecraft.world.item.Items.COBBLESTONE)));
        idle();
        check(ShulkerAccessClient.lastForDevelopment() == ShulkerAccessClient.Last.REFUSED
                && inventoryCount(net.minecraft.world.item.Items.COBBLESTONE) == 12, "a full box refuses; "
                + outcome());
        ctx.getInput().releaseShift();
        int[] fullFrames = unwatch();
        check(full.equals(totals()) && inventoryCount(net.minecraft.world.item.Items.COBBLESTONE) == 12,
                "partial and refused insertion conserved every item: " + full + " / " + totals());
        LOGGER.info("[inventorytabs] selection consistency: {} frames, {} wrong (full box)", fullFrames[0],
                fullFrames[1]);
        check(fullFrames[1] == 0, "a refused operation keeps the box shown: " + fullFrames[1] + " wrong frames");
        close();
    }
    /** Every Shulker Access operation through the view, conserving every item exactly (authoritative state). */
    private void operations() {
        openByHand(0);
        selectTab(2);
        var before = totals();
        ItemStack sword = boxItem(2, 0);
        click(cell(0)); // take the sword from cell 0
        idle();
        check(ItemStack.matches(serverCarried(), sword) && boxItem(2, 0).isEmpty(), "extract through the view; "
                + outcome());
        click(cell(0)); // insert it back into cell 0
        idle();
        check(serverCarried().isEmpty() && ItemStack.matches(boxItem(2, 0), sword), "insert; " + outcome());
        click(cell(0));
        idle();
        click(cell(4)); // swap the sword with the dirt in cell 4
        idle();
        check(serverCarried().is(net.minecraft.world.item.Items.DIRT) && ItemStack.matches(boxItem(2, 4), sword),
                "swap; " + outcome());
        click(cell(4)); // swap back
        idle();
        click(cell(0)); // and insert the sword where it was
        idle();
        check(serverCarried().isEmpty() && ItemStack.matches(boxItem(2, 0), sword), "reverse swap and insert; "
                + outcome());
        ctx.getInput().holdShift();
        click(cell(0)); // Shift + click: quick move out to the player's inventory
        idle();
        check(boxItem(2, 0).isEmpty(), "quick move out; " + outcome());
        click(slotCenter(inventorySlotOf(net.minecraft.world.item.Items.DIAMOND_SWORD))); // and back into the box
        idle();
        click(slotCenter(inventorySlotOf(net.minecraft.world.item.Items.FLINT))); // never into the hidden parent
        idle();
        ctx.getInput().releaseShift();
        check(before.equals(totals()), "all operations conserved every item: " + before + " / " + totals());
        check(boxContains(2, net.minecraft.world.item.Items.FLINT), "the flint went into the shown box; " + outcome());
        check(parentItem(0).getItem() == net.minecraft.world.item.Items.STONE && parentItem(0).getCount() == 10,
                "the hidden parent storage was never touched");
        shot("operations");
        close();
    }

    /** Hovering a parent box shows a corner button that selects its tab without moving the box. */
    private void quickAccess() {
        openByHand(0);
        var before = totals();
        int[] c = slotCenter(2);
        int[] corner = {c[0] + 4, c[1] - 4};
        hover(corner);
        shot("quick-button");
        click(corner);
        check(viewSlot() == 2, "the quick button selected the box's tab");
        check(before.equals(totals()) && serverCarried().isEmpty(), "the box did not move");
        close();
    }

    /**
     * Two-stage Escape [Approved 2026-12-17, PO, SA3.2]: the first returns to the parent and selects its tab, the
     * second closes. A carried stack stays on the cursor, then vanilla's close returns it; nothing is lost.
     */
    private void escapeAndSwitch() {
        openByHand(0);
        selectTab(5);
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc) instanceof ContainerScreen) && viewSlot() < 0,
                "Escape returned to the parent first");
        check(ctx.computeOnClient(mc -> session(mc).parentButton().isSelected()
                && session(mc).visibleButtons().stream().noneMatch(TabButton::isSelected)),
                "the first Escape selects the parent tab, no box tab stays selected");
        shot("escape-parent");
        selectTab(13);
        clickWidget(ctx.computeOnClient(mc -> session(mc).parentButton()));
        check(viewSlot() < 0 && ctx.computeOnClient(mc -> session(mc).parentButton().isSelected()),
                "the parent tab restores the parent grid");
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc) == null), "Escape on the parent closes the menu");
        // With a stack on the cursor taken from the box.
        openByHand(0);
        selectTab(2);
        var before = totals();
        click(cell(0));
        idle();
        check(serverCarried().is(net.minecraft.world.item.Items.DIAMOND_SWORD), "sword on the cursor");
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitTicks(2);
        check(viewSlot() < 0 && serverCarried().is(net.minecraft.world.item.Items.DIAMOND_SWORD),
                "the first Escape keeps the cursor");
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc) == null) && before.equals(totalsClosed()),
                "the second Escape closes and vanilla returns the cursor: nothing lost");
        // Put the sword back for the next scenarios.
        openByHand(0);
        selectTab(2);
        ctx.getInput().holdShift();
        click(slotCenter(inventorySlotOf(net.minecraft.world.item.Items.DIAMOND_SWORD)));
        idle();
        ctx.getInput().releaseShift();
        check(boxContains(2, net.minecraft.world.item.Items.DIAMOND_SWORD), "sword back in its box");
        int sword = boxCell(2, net.minecraft.world.item.Items.DIAMOND_SWORD);
        if (sword != 0) {
            click(cell(sword));
            idle();
            click(cell(0));
            idle();
        }
        close();
    }
    /** Moving, removing or replacing the source returns to the parent; nothing is retargeted. */
    private void removalAndReplacement() {
        openByHand(0);
        selectTab(5);
        cmd("item replace block " + at(CHEST) + " container.5 with minecraft:air");
        ctx.waitTicks(4);
        check(viewSlot() < 0 && session().boxes().size() == 2, "removed box: back to the parent, tab gone");
        cmd("item replace block " + at(CHEST) + " container.5 with " + STONE_BOX);
        ctx.waitTicks(4);
        check(viewSlot() < 0 && session().boxes().size() == 3, "an identical replacement is a new tab, not shown");
        selectTab(5);
        click(cell(0)); // take the stone: the token is now bound to this exact box
        idle();
        click(cell(0)); // and put it back; the next token is held for the same source
        idle();
        var before = totals();
        // Vanilla sends nothing for an identical replacement, so the view cannot see it; the server's token is bound
        // to the replaced stack and must refuse it. A fresh gesture then acts on the new box.
        cmd("item replace block " + at(CHEST) + " container.5 with " + STONE_BOX);
        ctx.waitTicks(4);
        click(cell(0));
        idle();
        check(ShulkerAccessClient.lastForDevelopment() == ShulkerAccessClient.Last.REFUSED
                && serverCarried().isEmpty() && before.equals(totals()),
                "an identical replacement does not inherit the transaction identity: " + outcome());
        click(cell(0));
        idle();
        check(serverCarried().is(net.minecraft.world.item.Items.STONE), "a fresh gesture acts on the new box; "
                + outcome());
        click(cell(0));
        idle();
        check(before.equals(totals()), "replacement round trip conserved every item");
        close();
    }

    /** One stable parent total; the box tab marks its internal matches; the view highlights them. */
    private void search() {
        openByHand(0);
        setSearch("diamond");
        long parentTotal = searchUnits();
        check(parentTotal == 1, "one diamond sword counted in the parent: " + parentTotal);
        check(ctx.computeOnClient(mc -> session(mc).visibleButtons().get(0).isMatched()
                && !session(mc).visibleButtons().get(1).isMatched()), "only the box holding a match is marked");
        selectTab(2);
        check(searchUnits() == parentTotal, "the parent total stays stable with the box shown, no double count");
        shot("search-view");
        setSearch("");
        close();
    }

    /**
     * 54 boxes: paging keeps the parent first. SA3.2 compact layout: a box tab lays the screen out as a single chest
     * (3 rows, vanilla's own background, centred where vanilla draws it), the player's inventory moves up, the tabs,
     * search and controls follow the image, hit testing follows, and the parent tab restores every position exactly.
     */
    private void doubleChest() {
        cmd("setblock " + at(DOUBLE_L) + " chest[facing=north,type=left]");
        cmd("setblock " + at(DOUBLE_R) + " chest[facing=north,type=right]");
        for (int i = 0; i < 27; i++) {
            cmd("item replace block " + at(DOUBLE_L) + " container." + i + " with minecraft:shulker_box");
            cmd("item replace block " + at(DOUBLE_R) + " container." + i + " with " + STONE_BOX);
        }
        openByHand(-3);
        InventoryTabsSession s = session();
        check(ctx.computeOnClient(mc -> ((ChestMenu) mc.player.containerMenu).getRowCount()) == 6, "a double chest");
        check(s.boxes().size() == 54, "54 box tabs: " + s.boxes().size());
        check(parentTab().equals("Large Chest"), "a double chest's name: " + parentTab());
        check(EraWidgets.visible(s.nextButton()) && s.parentButton().getX() < s.previousButton().getX(),
                "paged, the parent pinned first");
        int[] parentGeometry = geometry();
        var positions = positions();
        shot("double-parent-54");
        for (int i = 0; i < 20 && session().nextButton().active; i++) {
            clickWidget(session().nextButton());
        }
        TabButton last = ctx.computeOnClient(mc -> {
            var b = session(mc).visibleButtons();
            return b.get(b.size() - 1);
        });
        check(last.slot() == 53, "the last page ends with slot 53: " + last.slot());
        clickWidget(last);
        check(viewSlot() == 53, "the 54th box shown");
        check(EraWidgets.visible(session().parentButton()), "the parent tab stays reachable on the last page");
        int[] compact = geometry();
        int screenHeight = ctx.computeOnClient(mc -> ClientEra.screen(mc).height);
        check(parentGeometry[0] == 222 && compact[0] == 168 && compact[1] == 3
                && compact[2] == (screenHeight - 168) / 2,
                "compact 27-cell layout, centred as vanilla draws it: height " + parentGeometry[0] + " -> " + compact[0]
                        + ", rows " + compact[1] + ", top " + parentGeometry[2] + " -> " + compact[2]);
        check(ctx.computeOnClient(mc -> session(mc).parentButton().getBottom() <= compact[2]
                && session(mc).parentButton().getBottom() >= compact[2] - 40),
                "the tabs follow the compact image, directly above it");
        noOverlap("compact");
        check(ctx.computeOnClient(mc -> {
            var menu = mc.player.containerMenu;
            for (int i = 54; i < 90; i++) {
                if (menu.getSlot(i).y != positions.get(i)[1] - 54 || menu.getSlot(i).x != positions.get(i)[0]) {
                    return false;
                }
            }
            return true;
        }), "the player's inventory and hotbar moved up three rows");
        hitboxes("compact");
        shot("double-chest");
        shot("double-compact-27");
        // A real click on a moved player slot: vanilla takes and puts back the apple at its new position.
        var before = totals();
        int appleSlot = inventorySlotOf(net.minecraft.world.item.Items.APPLE);
        click(slotCenter(appleSlot));
        idle();
        check(serverCarried().is(net.minecraft.world.item.Items.APPLE), "the moved player slot takes a real click");
        click(slotCenter(appleSlot));
        idle();
        check(before.equals(totals()) && serverCarried().isEmpty(), "and puts it back; nothing lost");
        clickWidget(ctx.computeOnClient(mc -> session(mc).parentButton()));
        check(viewSlot() < 0 && java.util.Arrays.equals(parentGeometry, geometry()) && positions.equals(positions()),
                "the parent tab restores the 54-slot layout and every slot position exactly");
        hitboxes("parent");
        close();
    }
    private void barrelAndEnder() {
        cmd("setblock " + at(BARREL) + " barrel");
        cmd("item replace block " + at(BARREL) + " container.7 with " + SWORD_BOX);
        openByHand(2);
        check(session().boxes().size() == 1 && session().boxes().get(0).slot() == 7, "a barrel's box tab");
        check(parentTab().equals("Barrel"), "a barrel's name: " + parentTab());
        selectTab(7);
        check(viewSlot() == 7, "a barrel box shown");
        close();
        cmd("setblock " + at(ENDER) + " ender_chest");
        cmd("item replace entity @a enderchest.4 with " + SWORD_BOX);
        openByHand(6);
        check(session().boxes().size() == 1 && session().boxes().get(0).slot() == 4, "the Ender Chest's box tab");
        check(parentTab().equals("Ender Chest"), "an Ender Chest's name: " + parentTab());
        selectTab(4);
        shot("ender-chest");
        close();
    }

    /**
     * The hopper-fed chest (SA3.3): with vanilla's backing its boxes are interactive tabs; with Lithium's unqualified
     * backing the server refuses the parent's storage on the first observation, so no tab is ever offered.
     */
    private void lithium() {
        cmd("setblock " + at(HOPPER_CHEST) + " chest[facing=north]");
        cmd("item replace block " + at(HOPPER_CHEST) + " container.1 with " + SWORD_BOX);
        cmd("setblock " + at(HOPPER_CHEST.above()) + " hopper[facing=down]");
        cmd("item replace block " + at(HOPPER_CHEST.above()) + " container.0 with minecraft:gravel 2");
        ctx.waitTicks(30);
        boolean lithium = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("lithium");
        String backing = server.computeOnServer(sv -> {
            try {
                var f = net.minecraft.world.level.block.entity.ChestBlockEntity.class.getDeclaredField("items");
                f.setAccessible(true);
                return f.get(sv.overworld().getBlockEntity(HOPPER_CHEST)).getClass().getName();
            } catch (ReflectiveOperationException e) {
                return "unknown";
            }
        });
        openByHand(4);
        var before = totals();
        LOGGER.info("[inventorytabs] hopper-fed chest backing {} (lithium {}): tabs {} {}", backing, lithium,
                session().shown(), outcome());
        if (backing.endsWith("NonNullList")) {
            selectTab(1);
            click(cell(0));
            idle();
            check(ItemStack.matches(serverCarried(), new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD)),
                    "vanilla backing: extract through the view");
            click(cell(0));
            idle();
        } else {
            check(!session().shown() && session().boxes().isEmpty() && ctx.computeOnClient(mc ->
                    ShulkerAccessClient.parentState()) == ShulkerAccessClient.Parent.REFUSED,
                    "unqualified backing: no tab; " + outcome());
            hover(slotCenter(1));
            shot("lithium-no-tabs");
        }
        check(before.equals(totals()), "the hopper-fed chest conserved every item");
        close();
    }

    /**
     * GUI scales 2 and 3 in a 1280 × 720 window (scale 3 is the largest vanilla allows there): the double chest's tabs
     * sit above or, with no room above, in a column beside it, never over a slot or another widget, and a box shown
     * there uses the compact layout with correct hit testing.
     */
    private void smallScreens() {
        ctx.runOnClient(mc -> mc.getWindow().setWindowed(1280, 720));
        ctx.waitTicks(5);
        for (int scale : new int[] {2, 3}) {
            guiScale(scale);
            openByHand(-3);
            LOGGER.info("[inventorytabs] double chest at GUI scale {}: {} ({} slots)", scale,
                    session().placement().side(), session().placement().capacity());
            check(session().shown(), "tabs usable at GUI scale " + scale);
            noOverlap("scale " + scale);
            selectTab(0);
            hitboxes("scale " + scale);
            noOverlap("scale " + scale + " compact");
            shot("scale-" + scale);
            close();
        }
        ctx.getInput().resizeWindow(1920, 1080);
        guiScale(2);
    }

    /**
     * A resource pack that replaces vanilla's chest texture (as Recolourful Containers does): the compact layout is
     * drawn by vanilla's own background code with the pack's texture, and nothing is drawn below the compact image.
     */
    private void resourcePack() {
        writeContainerPack();
        enablePack(true);
        openByHand(-3);
        selectTab(0);
        int[] at = ctx.computeOnClient(mc -> {
            var acc = (ContainerScreenLayoutAccessor) ClientEra.screen(mc);
            var geo = (ContainerViewGeometryAccessor) ClientEra.screen(mc);
            double sc = mc.getWindow().getGuiScale();
            int left = acc.qolUnified$layoutLeft();
            int bottom = acc.qolUnified$layoutTop() + geo.qolUnified$viewImageHeight();
            return new int[] {(int) ((left + 3) * sc), (int) ((bottom - 3) * sc), (int) ((bottom + 6) * sc)};
        });
        Path file = ctx.takeScreenshot("inventorytabs-resource-pack-compact");
        try {
            var image = javax.imageio.ImageIO.read(file.toFile());
            int inside = image.getRGB(at[0], at[1]) & 0xFFFFFF;
            int below = image.getRGB(at[0], at[2]) & 0xFFFFFF;
            LOGGER.info("[inventorytabs] resource pack pixels: inside {} below {}", Integer.toHexString(inside),
                    Integer.toHexString(below));
            check(magenta(inside), "the pack's container texture draws the compact image: " + Integer.toHexString(inside));
            check(!magenta(below), "nothing of the container is drawn below the compact image: "
                    + Integer.toHexString(below));
        } catch (java.io.IOException e) {
            throw new AssertionError("screenshot", e);
        }
        close();
        enablePack(false);
    }

    private static boolean magenta(int rgb) {
        return (rgb >> 16 & 0xFF) > 200 && (rgb >> 8 & 0xFF) < 60 && (rgb & 0xFF) > 200;
    }

    /**
     * Inventory Sort is suspended and absent (SA3.3): no feature, no control in the parent or a shown box, and its
     * storage key never sorts anything, hidden parent included.
     */
    private void sorting() {
        on(core -> check(!core.choices().containsKey("inventory_sort"), "Inventory Sort is not registered"));
        openByHand(0);
        check(!sortControl(), "no sort control in the parent view");
        selectTab(2);
        check(!sortControl(), "no sort control with a box shown");
        var parent = parentSlots();
        var before = totals();
        ctx.getInput().pressKey(InputConstants.KEY_K);
        ctx.waitTicks(10);
        check(parent.equals(parentSlots()) && before.equals(totals()), "no key sorts the hidden parent");
        shot("no-sort-controls");
        close();
    }

    private void portuguese() {
        language("pt_br");
        openByHand(0);
        String text = ctx.computeOnClient(mc ->
                net.minecraft.network.chat.Component.translatable("qol_unified.inventory_tabs.quick").getString());
        check(text.equals("Mostrar esta caixa em uma aba"), "Portuguese strings: " + text);
        shot("pt_br");
        close();
        language("en_us");
    }

    // ---- Experimental gate ----

    private void experimentalGate() {
        ctx.runOnClient(mc -> setGate(false));
        on(core -> check(core.lifecycle().state(ID) == FeatureState.INACTIVE && core.experimentalLocked(ID),
                "gate OFF: Inventory Tabs does not run"));
        ctx.runOnClient(mc -> setGate(true));
        on(core -> check(core.lifecycle().state(ID) == FeatureState.ACTIVE, "gate ON: the kept ON choice runs"));
    }

    private static void setGate(boolean on) {
        try {
            unified.settings.api.ExperimentalFeatures.setEnabled(on);
        } catch (java.io.IOException e) {
            throw new AssertionError("could not save the experimental gate", e);
        }
    }

    // ---- Tabs and view ----

    private InventoryTabsSession session() {
        return ctx.computeOnClient(InventoryTabsGameTest::session);
    }

    private static InventoryTabsSession session(Minecraft mc) {
        return ClientEra.screen(mc) == null ? null : InventoryTabsHooks.session(ClientEra.screen(mc));
    }

    private int viewSlot() {
        return ctx.computeOnClient(mc -> ClientEra.screen(mc) instanceof AbstractContainerScreen<?> s
                && ContainerViews.active(s) != null ? ContainerViews.active(s).boxSlot() : -1);
    }

    /** Clicks the box's tab, paging until it is visible. */
    private void selectTab(int slot) {
        for (int i = 0; i < 30 && viewSlot() != slot; i++) {
            check(ctx.computeOnClient(mc -> session(mc) != null && session(mc).shown()), "tabs shown to select " + slot
                    + " on " + ctx.computeOnClient(mc -> ClientEra.screen(mc) == null ? "no screen"
                    : ClientEra.screen(mc).getClass().getSimpleName() + " '" + ClientEra.screen(mc).getTitle().getString() + "' "
                    + ShulkerAccessClient.parentState() + " " + outcome()));
            TabButton b = ctx.computeOnClient(mc -> session(mc).visibleButtons().stream()
                    .filter(t -> t.slot() == slot).findFirst().orElse(null));
            if (b != null) {
                clickWidget(b);
                continue;
            }
            clickWidget(session().nextButton().active ? session().nextButton() : session().previousButton());
        }
        check(viewSlot() == slot, "box " + slot + " shown");
        ctx.waitTicks(4); // the schema's observation arrives
    }

    private void noOverlap(String what) {
        ctx.runOnClient(mc -> {
            var screen = ClientEra.screen(mc);
            var tabs = new java.util.ArrayList<AbstractWidget>(session(mc).visibleButtons());
            tabs.add(session(mc).parentButton());
            var acc = (ContainerScreenTabsAccessor) screen;
            boolean side = session(mc).placement().side() == TabLayout.Side.LEFT;
            for (AbstractWidget b : tabs) {
                check(b.getX() >= 0 && b.getY() >= 0 && b.getRight() <= screen.width && b.getBottom() <= screen.height,
                        what + ": tab on screen");
                check(side ? b.getRight() <= acc.qolUnified$tabsLeft() : b.getBottom() <= acc.qolUnified$tabsTop(),
                        what + ": tab outside the container");
                for (var child : screen.children()) {
                    if (child instanceof AbstractWidget w && EraWidgets.visible(w) && !(w instanceof TabButton)) {
                        check(!(b.getX() < w.getRight() && w.getX() < b.getRight() && b.getY() < w.getBottom()
                                && w.getY() < b.getBottom()), what + ": tab overlaps " + w.getClass().getSimpleName());
                    }
                }
            }
        });
    }

    /** Hit testing after a layout change: every visible slot's centre finds that slot; no cell finds a slot. */
    private void hitboxes(String what) {
        String failure = ctx.computeOnClient(mc -> {
            var screen = (AbstractContainerScreen<?>) ClientEra.screen(mc);
            var acc = (ContainerScreenLayoutAccessor) screen;
            for (Slot s : screen.getMenu().slots) {
                if (!s.isActive()) continue;
                Slot found = SlotLookup.at((ContainerScreenSlotsAccessor) screen, acc.qolUnified$layoutLeft() + s.x + 8,
                        acc.qolUnified$layoutTop() + s.y + 8);
                if (found != s) return "slot " + s.index + " found " + (found == null ? "nothing" : found.index);
            }
            if (ContainerViews.active(screen) != null) {
                for (int i = 0; i < 27; i++) {
                    int[] c = ContainerViews.cellCenter(screen, i);
                    if (SlotLookup.at((ContainerScreenSlotsAccessor) screen, c[0], c[1]) != null) return "cell " + i;
                }
            }
            return null;
        });
        check(failure == null, what + ": hit testing matches the drawn layout: " + failure);
    }
    private void setSearch(String text) {
        ctx.runOnClient(mc -> {
            var s = ((InventorySearchHolder) ClientEra.screen(mc)).qolUnified$searchSession();
            ((EditBox) s.fieldWidget()).setValue(text);
        });
        ctx.waitTicks(3);
    }

    private long searchUnits() {
        return ctx.computeOnClient(mc -> ((InventorySearchHolder) ClientEra.screen(mc)).qolUnified$searchSession()
                .matches().totals().units());
    }

    // ---- SA3.3 ----

    /**
     * Availability (SA3.3): tabs only with interactive Shulker Access; no lone parent tab for a parent without a box;
     * Shulker Access or Inventory Tabs off hides them while Shulker Preview stays; access lost while a box is shown
     * returns to the parent's own slots, layout and title.
     */
    private void availability() {
        openByHand(NO_BOX.getX());
        check(!session().shown() && session().boxes().isEmpty(), "no tab at all for a parent without a box");
        close();
        setFeature("shulker_access", false);
        openByHand(0);
        check(!session().shown() && session().boxes().isEmpty() && !ctx.computeOnClient(mc ->
                InventoryTabsHooks.quickButtonForDevelopment((AbstractContainerScreen<?>) ClientEra.screen(mc), 2)),
                "Shulker Access off: no tab, no quick button");
        on(core -> check(core.lifecycle().state("shulker_preview") == FeatureState.ACTIVE,
                "Shulker Preview stays available when Inventory Tabs is hidden"));
        hover(slotCenter(2));
        shot("sa-off-no-tabs");
        close();
        setFeature("shulker_access", true);
        setFeature(ID, false);
        openByHand(0);
        check(session() == null || !session().shown(), "Inventory Tabs off: no tab");
        close();
        setFeature(ID, true);
        openByHand(0);
        check(session().shown() && session().boxes().size() == 3, "available: the parent's three boxes");
        selectTab(5);
        check(screenTitle().equals("Shulker Box"), "the shown box's title: " + screenTitle());
        setFeature("shulker_access", false);
        ctx.waitTicks(3);
        check(viewSlot() == -1 && !session().shown(), "access lost: back to the parent, no tabs");
        check(screenTitle().equals("Chest"), "the parent's title restored: " + screenTitle());
        check(ctx.computeOnClient(mc -> {
            var menu = (ChestMenu) mc.player.containerMenu;
            for (int i = 0; i < 27; i++) if (!menu.getSlot(i).isActive() || menu.getSlot(i).x < 0) return false;
            return true;
        }), "the parent's slots are back");
        shot("access-lost");
        close();
        setFeature("shulker_access", true);
    }

    /**
     * Names (SA3.3): the parent tab shows the container's actual title, localized for an unnamed container, its
     * custom name with formatting otherwise, and vanilla's own name for a trapped chest. A shown box titles the screen
     * with its custom name or vanilla's Shulker Box title; the parent tab puts the parent's back.
     */
    private void titles() {
        openByHand(0);
        check(parentTab().equals("Chest") && screenTitle().equals("Chest"), "an unnamed chest: " + parentTab());
        check(!parentTab().contains("container") && !parentTab().contains("("), "no generic label: " + parentTab());
        selectTab(2);
        check(screenTitle().equals("Tools") && parentTab().equals("Chest"), "a named box titles the screen: "
                + screenTitle());
        shot("title-named-box");
        selectTab(5);
        check(screenTitle().equals("Shulker Box"), "an unnamed box: " + screenTitle());
        clickWidget(session().parentButton());
        check(viewSlot() == -1 && screenTitle().equals("Chest"), "the parent's own title back");
        close();
        openByHand(TRAPPED.getX());
        check(parentTab().equals("Trapped Chest") && screenTitle().equals("Chest"),
                "a trapped chest's tab uses vanilla's block name: " + parentTab());
        close();
        openByHand(NAMED.getX());
        check(parentTab().equals("My Storage") && ctx.computeOnClient(mc -> java.util.Objects.equals(
                session(mc).parentButton().getMessage().getStyle().getColor(),
                net.minecraft.network.chat.TextColor.fromLegacyFormat(net.minecraft.ChatFormatting.GOLD))),
                "a custom container name keeps its formatting: " + parentTab());
        selectTab(0);
        check(screenTitle().equals("Shulker Box"), "a box of a named chest: " + screenTitle());
        hover(new int[] {session().parentButton().getX() + 4, session().parentButton().getY() + 4});
        shot("title-named-container");
        clickWidget(session().parentButton());
        check(screenTitle().equals("My Storage"), "the custom title back: " + screenTitle());
        close();
        language("pt_br");
        openByHand(0);
        String chest = ctx.computeOnClient(mc -> net.minecraft.client.resources.language.I18n.get("container.chest"));
        check(!chest.equals("Chest") && parentTab().equals(chest), "Portuguese container name: " + parentTab());
        selectTab(5);
        String box = ctx.computeOnClient(mc -> net.minecraft.client.resources.language.I18n.get("container.shulkerBox"));
        check(!box.equals("Shulker Box") && screenTitle().equals(box), "Portuguese box title: " + screenTitle());
        shot("title-pt_br");
        close();
        language("en_us");
        openByHand(0);
        check(parentTab().equals("Chest"), "English again after switching back: " + parentTab());
        close();
    }

    /**
     * A resource pack that blanks container titles on purpose (titles drawn into its art): the screen keeps the
     * pack's blank title, the parent tab stays readable from the language files the game loaded, a named box keeps its
     * name. Disabling the pack (a resource reload) brings the plain titles back.
     */
    private void blankTitles() {
        Path dir = ctx.computeOnClient(mc -> mc.getResourcePackDirectory().resolve(TITLE_PACK));
        var format = net.minecraft.SharedConstants.getCurrentVersion()
                .packVersion(net.minecraft.server.packs.PackType.CLIENT_RESOURCES);
        String version = "[" + format.major() + ", " + format.minor() + "]";
        try {
            java.nio.file.Files.createDirectories(dir.resolve("assets/minecraft/lang"));
            java.nio.file.Files.writeString(dir.resolve("pack.mcmeta"), "{\"pack\": {\"description\": \"Unified SA3.3 "
                    + "blank titles\", \"min_format\": " + version + ", \"max_format\": " + version + "}}");
            java.nio.file.Files.writeString(dir.resolve("assets/minecraft/lang/en_us.json"),
                    "{\"container.chest\": \" \", \"container.shulkerBox\": \"\"}");
        } catch (java.io.IOException e) {
            throw new AssertionError("blank title pack", e);
        }
        enablePack(TITLE_PACK, true);
        openByHand(0);
        check(screenTitle().isBlank(), "the pack's blank screen title is kept: '" + screenTitle() + "'");
        check(parentTab().equals("Chest"), "the parent tab stays readable: '" + parentTab() + "'");
        selectTab(5);
        check(screenTitle().isBlank(), "an unnamed box follows the pack's blank title: '" + screenTitle() + "'");
        selectTab(2);
        check(screenTitle().equals("Tools"), "a named box keeps its name: " + screenTitle());
        shot("blank-titles");
        close();
        enablePack(TITLE_PACK, false);
        openByHand(0);
        check(parentTab().equals("Chest") && screenTitle().equals("Chest"), "plain titles after the reload");
        close();
    }

    /**
     * Inventory Mouse Tweaks over a shown box (SA3.3), every step a Shulker Access operation: right-drag places one
     * item per cell, left-drag collects into the cursor, Shift-drag moves player stacks into the box and the box's
     * stacks out. The wheel is refused with the notice. A right-drag that starts with a vanilla click on a player slot
     * never replays its cell steps under the new observation. The hidden parent stays exactly unchanged; every item is
     * conserved.
     */
    private void mouseTweaks() {
        var andesiteItem = net.minecraft.world.item.Items.ANDESITE;
        var cobble = net.minecraft.world.item.Items.COBBLESTONE;
        var apple = net.minecraft.world.item.Items.APPLE;
        openByHand(MT_CHEST.getX());
        selectTab(1);
        ctx.runOnClient(mc -> {
            ContainerViews.resetForDevelopment();
            ShulkerAccessHooks.resetGesturesForDevelopment();
        });
        var before = totals();
        var parent = parentSlots();
        int had = inventoryCount(andesiteItem);
        int andesite = inventorySlotOf(andesiteItem);
        click(slotCenter(andesite));
        idle();
        dragAcross(cell(0), List.of(cell(1), cell(2), cell(3), cell(4)), false, InputConstants.MOUSE_BUTTON_RIGHT);
        for (int c = 0; c < 5; c++) {
            check(boxItem(1, c).is(andesiteItem) && boxItem(1, c).getCount() == 1, "right-drag placed one in cell " + c
                    + ": " + boxItem(1, c));
        }
        check(serverCarried().getCount() == had - 5, "right-drag: the cursor gave five: " + serverCarried());
        shot("mt-right-drag");
        dragAcross(cell(0), List.of(cell(1), cell(2), cell(3), cell(4)), false, LEFT);
        check(boxEmpty(1) && serverCarried().getCount() == had, "left-drag collected the five back: "
                + serverCarried());
        click(slotCenter(andesite));
        idle();
        check(serverCarried().isEmpty() && inventoryCount(andesiteItem) == had, "the stack is back in the inventory");
        int cobbles = inventoryCount(cobble);
        int apples = inventoryCount(apple);
        dragAcross(slotCenter(inventorySlotOf(andesiteItem)), List.of(slotCenter(inventorySlotOf(cobble)),
                slotCenter(inventorySlotOf(apple))), true, LEFT);
        check(boxContains(1, andesiteItem) && boxContains(1, cobble) && boxContains(1, apple)
                && inventoryCount(andesiteItem) + inventoryCount(cobble) + inventoryCount(apple) == 0,
                "Shift-drag over the inventory moved each stack into the box");
        shot("mt-shift-drag-in");
        dragAcross(cell(0), cells(), true, LEFT);
        check(boxEmpty(1) && inventoryCount(andesiteItem) == had && inventoryCount(cobble) == cobbles
                && inventoryCount(apple) == apples, "Shift-drag over the cells moved every stack out");
        // The wheel (SA3.4, Q-SA33-1): one item per step between a cell and the inventory (details in parity()).
        click(slotCenter(inventorySlotOf(apple)));
        idle();
        click(cell(8));
        idle();
        var wheelBefore = totals();
        hover(cell(8));
        ctx.getInput().scroll(-1);
        idle();
        check(boxItem(1, 8).getCount() == apples - 1 && inventoryCount(apple) == 1 && wheelBefore.equals(totals()),
                "the wheel pushed exactly one apple out of the cell: " + boxItem(1, 8));
        hover(slotCenter(inventorySlotOf(apple)));
        ctx.getInput().scroll(-1);
        idle();
        check(boxItem(1, 8).getCount() == apples && inventoryCount(apple) == 0 && wheelBefore.equals(totals()),
                "and pushed it back into the same cell: " + boxItem(1, 8));
        // A right-drag starting with a vanilla click on a player slot (SA3.4, Q-SA33-2): every cell visited after it is
        // served (SA3.3 skipped them), each request built from the state the client shows then; a fresh observation
        // is asked for only when the menu's state moved past the last own answer. Nothing is replayed or lost.
        click(slotCenter(inventorySlotOf(andesiteItem)));
        idle();
        dragAcross(slotCenter(emptyInventorySlot()), List.of(cell(0), cell(1), cell(2)), false,
                InputConstants.MOUSE_BUTTON_RIGHT);
        long[] counters = ctx.computeOnClient(mc -> ShulkerAccessHooks.gestureCountersForDevelopment());
        LOGGER.info("[inventorytabs] Mouse Tweaks over a shown box: sent {}, skipped {}, stopped {}, observations {}; "
                + "clicks {}", counters[0], counters[1], counters[2], counters[3],
                ctx.computeOnClient(mc -> ContainerViews.sentClicksForDevelopment()));
        for (int c = 0; c < 3; c++) {
            check(boxItem(1, c).is(andesiteItem) && boxItem(1, c).getCount() == 1, "SA3.4: cell " + c
                    + " visited after the vanilla click got one: " + boxItem(1, c));
        }
        check(counters[2] == 0, "SA3.4: the right-drag ran to its end without a stop");
        click(slotCenter(inventorySlotOf(andesiteItem)));
        idle();
        if (!serverCarried().isEmpty()) {
            click(slotCenter(emptyInventorySlot()));
            idle();
        }
        dragAcross(cell(0), cells(), true, LEFT);
        check(boxEmpty(1) && serverCarried().isEmpty(), "the box emptied again: " + serverCarried() + " box "
                + boxSummary(1) + " counters " + java.util.Arrays.toString((long[]) ctx.computeOnClient(mc ->
                ShulkerAccessHooks.gestureCountersForDevelopment())) + " last " + outcome());
        var now = parentSlots();
        for (int i = 0; i < parent.size(); i++) {
            if (i == 1) continue;
            check(parent.get(i).equals(now.get(i)), "hidden parent slot " + i + " exactly unchanged: " + now.get(i));
        }
        check(before.equals(totals()), "Mouse Tweaks over the box conserved every item: " + before + " / " + totals());
        for (String line : ctx.computeOnClient(mc -> ContainerViews.sentClicksForDevelopment())) {
            int slot = Integer.parseInt(line.split(" ")[1]);
            check(slot >= 27 || slot < 0, "no vanilla click addressed the hidden parent: " + line);
        }
        close();
    }

    /**
     * Full, partial and refused transfers (SA3.3): a Shift-drag over the inventory into a nearly full box moves the
     * four cobblestone that fit, the server refuses the full box for the next stack and the gesture stops there,
     * discarding its remaining step. Rapid Shift-clicks and a tab change after them never reach another box.
     */
    private void transfers() {
        var cobble = net.minecraft.world.item.Items.COBBLESTONE;
        var andesite = net.minecraft.world.item.Items.ANDESITE;
        var apple = net.minecraft.world.item.Items.APPLE;
        openByHand(MT_CHEST.getX());
        selectTab(3);
        ctx.runOnClient(mc -> ShulkerAccessHooks.resetGesturesForDevelopment());
        var before = totals();
        int cobbles = inventoryCount(cobble);
        int andesites = inventoryCount(andesite);
        int apples = inventoryCount(apple);
        dragAcross(slotCenter(inventorySlotOf(cobble)), List.of(slotCenter(inventorySlotOf(andesite)),
                slotCenter(inventorySlotOf(apple))), true, LEFT);
        long[] counters = ctx.computeOnClient(mc -> ShulkerAccessHooks.gestureCountersForDevelopment());
        LOGGER.info("[inventorytabs] partial and refused: {} ; sent {}, skipped {}, stopped {}", outcome(),
                counters[0], counters[1], counters[2]);
        check(boxItem(3, 26).getCount() == 64 && inventoryCount(cobble) == cobbles - 4,
                "partial: the four that fit moved: " + boxItem(3, 26));
        check(inventoryCount(andesite) == andesites && inventoryCount(apple) == apples && counters[2] >= 1,
                "refused: the full box stopped the gesture, nothing more moved");
        check(before.equals(totals()), "partial and refused transfers conserved every item");
        shot("mt-partial-refused");
        // Rapid Shift-clicks, then at once a tab change: nothing reaches another box or the hidden parent.
        var parent = parentSlots();
        var otherBox = boxItem(1, 0);
        ctx.getInput().holdShift();
        for (int i = 0; i < 3; i++) {
            hover(slotCenter(inventorySlotOf(i == 0 ? apple : andesite)));
            ctx.runOnClient(mc -> button(mc, LEFT, true));
            ctx.runOnClient(mc -> button(mc, LEFT, false));
        }
        ctx.getInput().releaseShift();
        selectTab(1);
        idle();
        check(ItemStack.matches(otherBox, boxItem(1, 0)) && boxEmpty(1), "the other box got nothing");
        var now = parentSlots();
        for (int i = 0; i < parent.size(); i++) {
            if (i == 3) continue;
            check(parent.get(i).equals(now.get(i)), "rapid: parent slot " + i + " unchanged");
        }
        check(before.equals(totals()), "rapid input conserved every item");
        close();
    }

    /**
     * SA3.4 interaction parity over a shown box on the integrated host (inventory-tabs-v1.md SA3.4): single-item wheel
     * transfers both ways, rapid and reversed scrolling, direction and search order, merged, empty, full and
     * component-bearing destinations, a non-stackable item; vanilla's double-click collection from a cell and from a
     * player slot and Shift + double-click; even split refused; slot keys over a cell refused; a tab change, a late
     * answer, the menu closing while a step is pending, another source changing the box, an ordinary player-slot
     * update and the request budget. Every case checks the authoritative items (player, cursor, parent and box) and
     * the hidden parent.
     */
    private void parity() {
        var andesite = net.minecraft.world.item.Items.ANDESITE;
        var stone = net.minecraft.world.item.Items.STONE;
        var gravel = net.minecraft.world.item.Items.GRAVEL;
        var sword = net.minecraft.world.item.Items.DIAMOND_SWORD;
        var apple = net.minecraft.world.item.Items.APPLE;
        cmd("give @a minecraft:stone[custom_name=\"Gem\"] 5");
        cmd("give @a minecraft:stone 4");
        cmd("give @a minecraft:gravel 2");
        cmd("give @a minecraft:diamond_sword[damage=5] 1");
        openByHand(MT_CHEST.getX());
        selectTab(1);
        check(ctx.computeOnClient(mc -> unified.qol.core.companion.CompanionClient.shulkerSingleTransfers()),
                "the integrated host negotiated single-item transfers");
        check(boxEmpty(1), "parity starts from an empty box: " + boxSummary(1));
        ctx.runOnClient(mc -> {
            ContainerViews.resetForDevelopment();
            ShulkerAccessHooks.resetGesturesForDevelopment();
        });
        // Fixed cells for the cases below; the default order (last to first) is checked with the gravel.
        setMouseTweaks("wheel_search_order", "first_to_last");
        var before = totals();
        var parent = parentSlots();
        int had = inventoryCount(andesite);
        int[] stack = slotCenter(inventorySlotOf(andesite));
        // Push from a player stack (scrolling down, the normal direction): exactly one item per step.
        wheel(stack, -3);
        check(boxItem(1, 0).is(andesite) && boxItem(1, 0).getCount() == 3 && inventoryCount(andesite) == had - 3,
                "three wheel steps pushed three andesite into the first fitting cell: " + boxSummary(1));
        wheel(stack, 1);
        check(boxItem(1, 0).getCount() == 2 && inventoryCount(andesite) == had - 2, "one step up pulled one back");
        wheel(cell(0), -2);
        check(boxEmpty(1) && inventoryCount(andesite) == had, "from the cell: pushed both into the player's stack");
        // Rapid scrolling: twelve separate events without waiting, then five reversed ones.
        hover(slotCenter(inventorySlotOf(andesite)));
        for (int i = 0; i < 12; i++) ctx.getInput().scroll(-1);
        idle();
        check(boxItem(1, 0).getCount() == 12 && inventoryCount(andesite) == had - 12, "rapid scrolling moved one per "
                + "step, twelve: " + boxSummary(1));
        for (int i = 0; i < 5; i++) ctx.getInput().scroll(1);
        idle();
        check(boxItem(1, 0).getCount() == 7 && inventoryCount(andesite) == had - 7, "reversed: five came back");
        wheel(cell(0), -7);
        check(boxEmpty(1) && inventoryCount(andesite) == had && before.equals(totals()), "all back, conserved");
        shot("sa34-wheel");
        // Direction: inverted pushes when scrolling up.
        setMouseTweaks("wheel_direction", "inverted");
        wheel(stack, 1);
        check(boxItem(1, 0).getCount() == 1 && inventoryCount(andesite) == had - 1, "inverted: up pushed one");
        wheel(cell(0), 1);
        check(boxEmpty(1), "inverted: up over the cell pushed it back");
        setMouseTweaks("wheel_direction", "normal");
        // Search order, with no stack of the item on the other side: the first empty slot in that order.
        setMouseTweaks("wheel_search_order", "last_to_first");
        wheel(slotCenter(inventorySlotOf(gravel)), -1);
        check(boxItem(1, 26).is(gravel), "last to first: into the box's last free cell: " + boxSummary(1));
        wheel(slotCenter(inventorySlotOf(gravel)), -1);
        check(inventoryCount(gravel) == 0 && boxContains(1, gravel), "both gravel went into the box");
        int gravelCell = boxCell(1, gravel);
        wheel(cell(gravelCell), -1);
        int last = ctx.computeOnClient(mc -> playerSlotsWith(mc, gravel).getLast());
        check(last == ctx.computeOnClient(InventoryTabsGameTest::lastEmptyOrGravel), "last to first: the last free "
                + "player slot: " + last);
        setMouseTweaks("wheel_search_order", "first_to_last");
        wheel(slotCenter(last), -1); // back in, then out again in the other order
        wheel(cell(gravelCell), -1);
        int first = ctx.computeOnClient(mc -> playerSlotsWith(mc, gravel).getFirst());
        check(first < last, "first to last: an earlier player slot (" + first + " before " + last + ")");
        for (int guard = 0; guard < 4 && inventoryCount(gravel) > 0; guard++) {
            wheel(slotCenter(inventorySlotOf(gravel)), -8);
        }
        check(inventoryCount(gravel) == 0, "the gravel is in the box");
        // Components: a named stone never merges with plain stone, and a pull takes only the named kind.
        int[] named = slotCenter(slotWithName("Gem"));
        wheel(named, -2);
        int namedCell = cellWithName(1, "Gem");
        wheel(slotCenter(plainStoneSlot()), -1);
        int plainCell = cellWithoutName(1, stone);
        check(namedCell != plainCell && boxItem(1, namedCell).getCount() == 2 && boxItem(1, plainCell).getCount() == 1,
                "named and plain stone kept apart: " + boxSummary(1));
        wheel(cell(namedCell), 1);
        check(boxItem(1, namedCell).getCount() == 3 && boxItem(1, plainCell).getCount() == 1
                && "Gem".equals(boxItem(1, namedCell).getHoverName().getString()), "a pull took a named stone only");
        // A non-stackable item with a component moves whole, components intact.
        ItemStack swordBefore = server.computeOnServer(sv -> {
            var inv = player(sv).getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(sword)) return inv.getItem(i).copy();
            return ItemStack.EMPTY;
        });
        wheel(slotCenter(inventorySlotOf(sword)), -1);
        int swordCell = boxCell(1, sword);
        check(ItemStack.matches(swordBefore, boxItem(1, swordCell)) && inventoryCount(sword) == 0,
                "the sword moved whole with its damage: " + boxItem(1, swordCell));
        wheel(cell(swordCell), 1);
        check(ItemStack.matches(swordBefore, boxItem(1, swordCell)), "a pull into a full non-stackable cell moves "
                + "nothing");
        wheel(cell(swordCell), -1);
        check(inventoryCount(sword) == 1 && !boxContains(1, sword), "and pushed back out");
        var mid = totals();
        // A full box: nothing fits, the step is not sent.
        selectTab(3);
        long sentBefore = ctx.computeOnClient(mc -> ShulkerAccessClient.sentActionsForDevelopment());
        wheel(stack, -1);
        check(ctx.computeOnClient(mc -> ShulkerAccessClient.sentActionsForDevelopment()) == sentBefore
                && mid.equals(totals()), "a full box: nothing to send, nothing moved");
        selectTab(1);
        // Empty the box again (Shift + click), so the cases below start from known cells.
        ctx.getInput().holdShift();
        for (int c = 0; c < 27; c++) {
            if (!boxItem(1, c).isEmpty()) {
                click(cell(c));
                idle();
            }
        }
        ctx.getInput().releaseShift();
        check(boxEmpty(1) && mid.equals(totals()), "the box emptied with Shift + clicks: " + boxSummary(1));
        // Vanilla's double-click from a cell: the pickup, then every andesite of the player's inventory.
        wheel(slotCenter(inventorySlotOf(andesite)), -4);
        check(boxItem(1, 0).is(andesite) && boxItem(1, 0).getCount() == 4, "four andesite in cell 0");
        cmd("item replace entity @a inventory.26 with minecraft:andesite 8");
        ctx.waitTicks(4);
        var withExtra = totals();
        int all = inventoryCount(andesite) + 4;
        doubleClick(cell(0), false);
        check(serverCarried().is(andesite) && serverCarried().getCount() == all && inventoryCount(andesite) == 0
                && !boxContains(1, andesite), "double-click on a cell collected every andesite: " + serverCarried() + " box " + boxSummary(1)
                + " inventory " + inventoryCount(andesite) + "/" + all + " counters " + java.util.Arrays.toString(
                ctx.<long[], RuntimeException>computeOnClient(mc -> ShulkerAccessHooks.gestureCountersForDevelopment())) + " " + outcome()
                + " clicks " + ctx.computeOnClient(mc -> ContainerViews.sentClicksForDevelopment()));
        shot("sa34-double-click");
        click(slotCenter(emptyInventorySlot()));
        idle();
        // From a player slot: right-drag one into three cells first, then double-click the stack.
        click(slotCenter(inventorySlotOf(andesite)));
        idle();
        dragAcross(cell(0), List.of(cell(1), cell(2)), false, InputConstants.MOUSE_BUTTON_RIGHT);
        click(slotCenter(emptyInventorySlot()));
        idle();
        doubleClick(slotCenter(inventorySlotOf(andesite)), false);
        check(serverCarried().getCount() == all && !boxContains(1, andesite), "double-click on a player slot "
                + "collected the cells too: " + serverCarried() + " " + boxSummary(1));
        click(slotCenter(emptyInventorySlot()));
        idle();
        // Shift + double-click on a cell: every andesite of the box goes out.
        click(slotCenter(inventorySlotOf(andesite)));
        idle();
        dragAcross(cell(4), List.of(cell(5), cell(6)), false, InputConstants.MOUSE_BUTTON_RIGHT);
        click(slotCenter(emptyInventorySlot()));
        idle();
        doubleClick(cell(4), true);
        check(!boxContains(1, andesite) && inventoryCount(andesite) == all,
                "Shift + double-click moved every andesite out: " + boxSummary(1) + " " + inventoryCount(andesite));
        check(withExtra.equals(totals()), "double-clicks conserved every item");
        // SA3.5 even split (vanilla's left drag), one atomic spread (Q-SA34-2): every destination gets
        // floor(count / destinations), the rest stays on the cursor.
        check(ctx.computeOnClient(mc -> unified.qol.core.companion.CompanionClient.shulkerSpreads()
                && unified.qol.core.companion.CompanionClient.shulkerPlayerSwaps()),
                "the integrated host negotiated the even split and swaps");
        var split = totals();
        click(slotCenter(inventorySlotOf(andesite)));
        idle();
        int cursor = serverCarried().getCount();
        check(cursor >= 3, "enough andesite on the cursor for three cells: " + cursor);
        long spreadsBefore = ctx.computeOnClient(mc -> ShulkerAccessClient.sentActionsForDevelopment());
        dragAcross(cell(10), List.of(cell(11), cell(12)), false, LEFT);
        int per = cursor / 3;
        check(boxItem(1, 10).getCount() == per && boxItem(1, 11).getCount() == per && boxItem(1, 12).getCount() == per
                && serverCarried().getCount() == cursor - 3 * per
                && ctx.computeOnClient(mc -> ShulkerAccessClient.sentActionsForDevelopment()) == spreadsBefore + 1,
                "even split over three cells: " + per + " each, the rest on the cursor, one request: " + boxSummary(1)
                        + " cursor " + serverCarried());
        check(split.equals(totals()), "the even split conserved every item");
        shot("sa35-spread");
        if (!serverCarried().isEmpty()) {
            click(cell(10)); // the rest joins the first cell
            idle();
        }
        // Mixed: cells and player slots in one gesture, onto an existing stack too (cell 10 holds andesite).
        cmd("give @a minecraft:brick 10");
        ctx.waitTicks(4);
        var mixed = totals();
        int[] spare = ctx.computeOnClient(mc -> {
            int[] out = new int[3];
            int n = 0;
            for (Slot s : mc.player.containerMenu.slots) {
                if (n < 3 && s.container == mc.player.getInventory() && !s.hasItem() && s.getContainerSlot() >= 9) {
                    out[n++] = s.index;
                }
            }
            if (n < 3) throw new AssertionError("three empty player slots");
            return out;
        });
        click(slotCenter(inventorySlotOf(net.minecraft.world.item.Items.BRICK)));
        idle();
        // The press on cell 13 (empty), then cell 10 (andesite: not a destination, as in vanilla), a player slot,
        // cell 14 and another player slot: four destinations, two each, two left on the cursor.
        dragAcross(cell(13), List.of(cell(10), slotCenter(spare[0]), cell(14), slotCenter(spare[1])), false, LEFT);
        int[] bricks = ctx.computeOnClient(mc -> new int[] {mc.player.containerMenu.getSlot(spare[0]).getItem().getCount(),
                mc.player.containerMenu.getSlot(spare[1]).getItem().getCount()});
        check(boxItem(1, 13).is(net.minecraft.world.item.Items.BRICK) && boxItem(1, 13).getCount() == 2
                && boxItem(1, 14).getCount() == 2 && bricks[0] == 2 && bricks[1] == 2 && serverCarried().getCount() == 2
                && boxItem(1, 10).is(andesite), "mixed even split: two in each cell and player slot, andesite untouched, "
                        + "two on the cursor: " + boxSummary(1) + " " + java.util.Arrays.toString(bricks) + " cursor "
                        + serverCarried());
        check(mixed.equals(totals()), "the mixed even split conserved every item");
        // Player slots only, from an empty one (a press on the cursor's item is Mouse Tweaks' collection): vanilla's
        // own split over visible slots (one each), never a box request.
        long playerOnly = ctx.computeOnClient(mc -> ShulkerAccessClient.sentActionsForDevelopment());
        dragAcross(slotCenter(spare[2]), List.of(slotCenter(spare[0])), false, LEFT);
        bricks = ctx.computeOnClient(mc -> new int[] {mc.player.containerMenu.getSlot(spare[2]).getItem().getCount(),
                mc.player.containerMenu.getSlot(spare[0]).getItem().getCount()});
        check(bricks[0] == 1 && bricks[1] == 3 && serverCarried().isEmpty()
                && ctx.computeOnClient(mc -> ShulkerAccessClient.sentActionsForDevelopment()) == playerOnly,
                "player slots only: vanilla's split, no Shulker Access request: " + java.util.Arrays.toString(bricks));
        check(mixed.equals(totals()), "the vanilla split conserved every item");
        // Back where it was: the bricks out of the box, the andesite stack whole in cell 10.
        ctx.getInput().holdShift();
        click(cell(13));
        idle();
        click(cell(14));
        idle();
        ctx.getInput().releaseShift();
        for (int c : new int[] {11, 12}) {
            click(cell(c));
            idle();
            click(cell(10));
            idle();
        }
        check(boxItem(1, 10).getCount() == cursor && boxItem(1, 11).isEmpty() && boxItem(1, 12).isEmpty()
                && !boxContains(1, net.minecraft.world.item.Items.BRICK), "cells restored: " + boxSummary(1));
        // SA3.5 swaps (Q-SA34-2): a number key over a cell swaps it with that hotbar slot, the offhand key with the
        // offhand, whole stacks, components intact, never split or dropped.
        int hotbar = server.computeOnServer(sv -> {
            var inv = player(sv).getInventory();
            for (int i = 0; i < 9; i++) if (inv.getItem(i).isEmpty()) return i;
            return -1;
        });
        check(hotbar >= 0 && server.computeOnServer(sv -> player(sv).getOffhandItem().isEmpty()),
                "an empty hotbar slot and an empty offhand for the swaps");
        cmd("item replace entity @a hotbar." + hotbar + " with minecraft:diamond_sword[damage=7]");
        ctx.waitTicks(4);
        var swaps = totals();
        ItemStack swordHeld = server.computeOnServer(sv -> player(sv).getInventory().getItem(hotbar).copy());
        ItemStack andesiteCell = boxItem(1, 10);
        hover(cell(10));
        ctx.getInput().pressKey(InputConstants.KEY_1 + hotbar);
        idle();
        check(ItemStack.matches(boxItem(1, 10), swordHeld)
                && ItemStack.matches(server.computeOnServer(sv -> player(sv).getInventory().getItem(hotbar).copy()),
                        andesiteCell), "number key: the cell and the hotbar slot swapped whole, the sword's damage "
                                + "intact: " + boxItem(1, 10));
        ctx.getInput().pressKey(InputConstants.KEY_1 + hotbar);
        idle();
        check(ItemStack.matches(boxItem(1, 10), andesiteCell), "and back");
        ctx.getInput().pressKey(o -> o.keySwapOffhand);
        idle();
        check(ItemStack.matches(server.computeOnServer(sv -> player(sv).getOffhandItem().copy()), andesiteCell)
                && boxItem(1, 10).isEmpty() && ItemStack.matches(ctx.computeOnClient(mc -> mc.player.getOffhandItem()
                        .copy()), andesiteCell), "offhand key: the cell's stack in the offhand, on the server and the "
                                + "client");
        shot("sa35-offhand");
        ctx.getInput().pressKey(o -> o.keySwapOffhand);
        idle();
        check(ItemStack.matches(boxItem(1, 10), andesiteCell) && server.computeOnServer(sv ->
                player(sv).getOffhandItem().isEmpty()), "and back from the offhand");
        check(swaps.equals(totals()), "the swaps conserved every item");
        // A box may not enter a box: refused before any request, nothing moves.
        cmd("item replace entity @a hotbar." + hotbar + " with minecraft:shulker_box");
        ctx.waitTicks(4);
        ctx.runOnClient(mc -> ContainerViews.resetForDevelopment());
        var nested = totals();
        hover(cell(20));
        ctx.getInput().pressKey(InputConstants.KEY_1 + hotbar);
        idle();
        check(nested.equals(totals()) && boxItem(1, 20).isEmpty()
                && ctx.computeOnClient(mc -> ContainerViews.noticeForDevelopment()) == ContainerViews.Notice.BLOCKED,
                "a Shulker Box in the hotbar never swaps into the box");
        cmd("item replace entity @a hotbar." + hotbar + " with minecraft:air");
        ctx.waitTicks(4);
        // The drop key over a cell stays refused (no safe transaction boundary, deferred to SA5): nothing moves and
        // no item entity appears.
        ctx.runOnClient(mc -> ContainerViews.resetForDevelopment());
        var keys = totals();
        int entities = server.computeOnServer(sv -> player(sv).level().getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class, player(sv).getBoundingBox().inflate(16)).size());
        hover(cell(10));
        ctx.getInput().pressKey(o -> o.keyDrop);
        ctx.waitTicks(4);
        check(keys.equals(totals()) && ItemStack.matches(andesiteCell, boxItem(1, 10))
                && server.computeOnServer(sv -> player(sv).level().getEntitiesOfClass(
                        net.minecraft.world.entity.item.ItemEntity.class, player(sv).getBoundingBox().inflate(16)).size())
                        == entities
                && ctx.computeOnClient(mc -> ContainerViews.noticeForDevelopment()) == ContainerViews.Notice.BLOCKED,
                "the drop key over a cell: refused with the notice, nothing moved, no item entity");
        // A tab change while a gesture runs (a late answer holds it): a tab press waits like every click while a step is
        // in flight; a selection made anyway (another feature) shows the other box, and every queued step still goes
        // to the box the gesture started on, never to the newly shown one.
        ctx.getInput().holdShift(); // empty the cell again
        click(cell(10));
        idle();
        ctx.getInput().releaseShift();
        check(boxEmpty(1), "the box is empty again: " + boxSummary(1));
        var late = totals();
        var otherBox = boxSummary(3);
        server.runOnServer(sv -> unified.qol.core.companion.IntegratedHost.holdShulkerResultsForDevelopment(true));
        hover(slotCenter(inventorySlotOf(andesite)));
        ctx.getInput().scroll(-4);
        ctx.waitTicks(4);
        check(ctx.computeOnClient(mc -> ShulkerAccessHooks.gestureRunningForDevelopment()), "a late answer holds the "
                + "gesture");
        TabButton three = ctx.computeOnClient(mc -> session(mc).visibleButtons().stream().filter(t -> t.slot() == 3)
                .findFirst().orElseThrow());
        clickWidget(three);
        check(viewSlot() == 1, "a tab press while a step is in flight waits");
        ctx.runOnClient(mc -> ContainerViews.select((AbstractContainerScreen<?>) ClientEra.screen(mc), 3));
        check(viewSlot() == 3, "a selection made anyway shows box 3");
        server.runOnServer(sv -> {
            unified.qol.core.companion.IntegratedHost.holdShulkerResultsForDevelopment(false);
            unified.qol.core.companion.IntegratedHost.releaseShulkerResultsForDevelopment();
        });
        idle();
        check(boxItem(1, 0).getCount() == 4 && otherBox.equals(boxSummary(3)) && late.equals(totals()),
                "the late answer completed and the rest followed into box 1, box 3 untouched: " + boxSummary(1));
        selectTab(1);
        // An ordinary update of a player slot during a gesture: the gesture asks for a fresh observation and goes on.
        ctx.runOnClient(mc -> ShulkerAccessHooks.resetGesturesForDevelopment());
        server.runOnServer(sv -> unified.qol.core.companion.IntegratedHost.holdShulkerResultsForDevelopment(true));
        int inCell = boxItem(1, 0).getCount();
        hover(cell(0));
        ctx.getInput().scroll(-3);
        ctx.waitTicks(4);
        cmd("give @a minecraft:flint 1");
        ctx.waitTicks(4);
        server.runOnServer(sv -> {
            unified.qol.core.companion.IntegratedHost.holdShulkerResultsForDevelopment(false);
            unified.qol.core.companion.IntegratedHost.releaseShulkerResultsForDevelopment();
        });
        idle();
        long[] counters = ctx.computeOnClient(mc -> ShulkerAccessHooks.gestureCountersForDevelopment());
        LOGGER.info("[inventorytabs] SA3.4 player-slot update during a gesture: sent {}, skipped {}, stopped {}, "
                + "observations {}", counters[0], counters[1], counters[2], counters[3]);
        check(boxItem(1, 0).getCount() == inCell - 3 && counters[2] == 0 && counters[3] >= 1, "an ordinary player-slot update did not stop the "
                + "gesture: " + boxSummary(1));
        late = totals();
        // Another source changes the box while a step is pending. The client cannot tell that change from its own
        // write until the answer comes; the answer's state id then no longer matches the menu, so the gesture asks for
        // a fresh observation and builds its remaining steps from it (Q-SA33-2), or stops and says why. Either way
        // nothing is replayed, lost or duplicated.
        server.runOnServer(sv -> unified.qol.core.companion.IntegratedHost.holdShulkerResultsForDevelopment(true));
        hover(slotCenter(inventorySlotOf(andesite)));
        ctx.getInput().scroll(-4);
        ctx.waitTicks(4);
        server.runOnServer(sv -> {
            var chest = (Container) sv.overworld().getBlockEntity(MT_CHEST);
            ItemStack box = chest.getItem(1).copy();
            NonNullList<ItemStack> inner = NonNullList.withSize(27, ItemStack.EMPTY);
            box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(inner);
            inner.set(26, new ItemStack(net.minecraft.world.item.Items.FEATHER));
            box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(inner));
            chest.setItem(1, box);
            chest.setChanged();
        });
        ctx.waitTicks(4);
        server.runOnServer(sv -> {
            unified.qol.core.companion.IntegratedHost.holdShulkerResultsForDevelopment(false);
            unified.qol.core.companion.IntegratedHost.releaseShulkerResultsForDevelopment();
        });
        idle();
        counters = ctx.computeOnClient(mc -> ShulkerAccessHooks.gestureCountersForDevelopment());
        var expected = new HashMap<>(late);
        var feather = new HashMap<String, Integer>();
        add(feather, new ItemStack(net.minecraft.world.item.Items.FEATHER));
        feather.forEach((k, v) -> expected.merge(k, v, Integer::sum));
        LOGGER.info("[inventorytabs] SA3.4 concurrent change: {} ; counters {}", boxSummary(1),
                java.util.Arrays.toString(counters));
        check(boxItem(1, 26).is(net.minecraft.world.item.Items.FEATHER) && boxItem(1, 0).getCount() <= 7,
                "the other source's feather kept, at most the four steps applied: " + boxSummary(1));
        check(expected.equals(totals()), "concurrent change: every item conserved (plus the feather): " + totals());
        // (The request budget is the desk's: ShulkerDeskTest exhausts it; a BUSY answer stops a gesture like any
        // other refusal, through the same path as STALE.)
        // The menu closes while a step is pending: the late answer applies on the server, nothing more is sent and
        // nothing is lost.
        server.runOnServer(sv -> unified.qol.core.companion.IntegratedHost.holdShulkerResultsForDevelopment(true));
        hover(slotCenter(inventorySlotOf(andesite)));
        ctx.getInput().scroll(-3);
        ctx.waitTicks(4);
        var open = totals();
        close();
        server.runOnServer(sv -> {
            unified.qol.core.companion.IntegratedHost.holdShulkerResultsForDevelopment(false);
            unified.qol.core.companion.IntegratedHost.releaseShulkerResultsForDevelopment();
        });
        ctx.waitTicks(10);
        check(!ctx.computeOnClient(mc -> ShulkerAccessHooks.gestureRunningForDevelopment()), "closing ended the gesture");
        var closed = mtTotals();
        check(open.equals(closed), "closing during a pending step conserved every item: " + open + " / " + closed);
        setMouseTweaks("wheel_search_order", "last_to_first");
        // Put everything back where it was for the next scenarios.
        openByHand(MT_CHEST.getX());
        selectTab(1);
        dragAcross(cell(0), cells(), true, LEFT);
        var now = parentSlots();
        for (int i = 0; i < parent.size(); i++) {
            if (i == 1) continue;
            check(parent.get(i).equals(now.get(i)), "SA3.4: hidden parent slot " + i + " exactly unchanged: " + now.get(i));
        }
        for (String line : ctx.computeOnClient(mc -> ContainerViews.sentClicksForDevelopment())) {
            int slot = Integer.parseInt(line.split(" ")[1]);
            check(slot >= 27 || slot < 0, "SA3.4: no vanilla click addressed the hidden parent: " + line);
        }
        check(boxEmpty(1), "the box is empty again: " + boxSummary(1));
        close();
        // Take back what this scenario gave, so the scenarios after it count the fixture's items only.
        for (String extra : List.of("stone", "gravel", "feather", "diamond_sword", "brick")) {
            cmd("clear @a minecraft:" + extra);
        }
        cmd("clear @a minecraft:flint 1");
        ctx.waitTicks(2);
    }

    /** Scrolls {@code amount} (negative: down) over a point, then waits for the gesture. */
    private void wheel(int[] at, int amount) {
        hover(at);
        ctx.getInput().scroll(amount);
        idle();
    }

    /** Two presses of the left button within vanilla's double-click window; Shift held when asked. */
    private void doubleClick(int[] at, boolean shift) {
        hover(at);
        if (shift) ctx.getInput().holdShift();
        ctx.runOnClient(mc -> {
            button(mc, LEFT, true);
            button(mc, LEFT, false);
        });
        ctx.waitTicks(1);
        ctx.runOnClient(mc -> {
            button(mc, LEFT, true);
            button(mc, LEFT, false);
        });
        if (shift) ctx.getInput().releaseShift();
        idle();
    }

    private void setMouseTweaks(String key, Object value) {
        on(core -> {
            var choice = core.choices().get("mouse_tweaks");
            core.saveAndApply(Map.of("mouse_tweaks", choice.withSettings(choice.settings().with(key, value))));
        });
        ctx.waitTicks(2);
    }

    private static List<Integer> playerSlotsWith(Minecraft mc, net.minecraft.world.item.Item item) {
        List<Integer> out = new java.util.ArrayList<>();
        for (Slot s : mc.player.containerMenu.slots) {
            if (s.container == mc.player.getInventory() && s.getContainerSlot() < 36 && s.getItem().is(item)) {
                out.add(s.index);
            }
        }
        return out;
    }

    /** The highest menu index among the player's storage slots that are empty or hold gravel. */
    private static int lastEmptyOrGravel(Minecraft mc) {
        int found = -1;
        for (Slot s : mc.player.containerMenu.slots) {
            if (s.container == mc.player.getInventory() && s.getContainerSlot() < 36
                    && (!s.hasItem() || s.getItem().is(net.minecraft.world.item.Items.GRAVEL))) {
                found = s.index;
            }
        }
        return found;
    }

    private int slotWithName(String name) {
        return ctx.computeOnClient(mc -> {
            for (Slot s : mc.player.containerMenu.slots) {
                if (s.container == mc.player.getInventory() && s.getItem().has(DataComponents.CUSTOM_NAME)
                        && name.equals(s.getItem().getHoverName().getString())) return s.index;
            }
            throw new AssertionError("no " + name + " in the inventory");
        });
    }

    private int plainStoneSlot() {
        return ctx.computeOnClient(mc -> {
            for (Slot s : mc.player.containerMenu.slots) {
                if (s.container == mc.player.getInventory() && s.getItem().is(net.minecraft.world.item.Items.STONE)
                        && !s.getItem().has(DataComponents.CUSTOM_NAME)) return s.index;
            }
            throw new AssertionError("no plain stone in the inventory");
        });
    }

    private int cellWithName(int boxSlot, String name) {
        for (int i = 0; i < 27; i++) {
            ItemStack it = boxItem(boxSlot, i);
            if (it.has(DataComponents.CUSTOM_NAME) && name.equals(it.getHoverName().getString())) return i;
        }
        throw new AssertionError("no " + name + " in box " + boxSlot);
    }

    private int cellWithoutName(int boxSlot, net.minecraft.world.item.Item item) {
        for (int i = 0; i < 27; i++) {
            ItemStack it = boxItem(boxSlot, i);
            if (it.is(item) && !it.has(DataComponents.CUSTOM_NAME)) return i;
        }
        throw new AssertionError("no plain " + item + " in box " + boxSlot);
    }

    /** The player's items, the cursor and the Mouse Tweaks chest (with its boxes), whether or not it is open. */
    private Map<String, Integer> mtTotals() {
        return server.computeOnServer(sv -> {
            ServerPlayer p = player(sv);
            Map<String, Integer> out = new HashMap<>();
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) add(out, p.getInventory().getItem(i));
            var chest = (Container) sv.overworld().getBlockEntity(MT_CHEST);
            for (int i = 0; i < chest.getContainerSize(); i++) add(out, chest.getItem(i));
            add(out, p.containerMenu.getCarried());
            return out;
        });
    }

    private String parentTab() {
        return ctx.computeOnClient(mc -> session(mc).parentButton().getMessage().getString());
    }

    private String screenTitle() {
        return ctx.computeOnClient(mc -> ClientEra.screen(mc).getTitle().getString());
    }

    private String boxSummary(int boxSlot) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < 27; i++) if (!boxItem(boxSlot, i).isEmpty()) out.append(i).append('=').append(boxItem(boxSlot, i)).append(' ');
        return out.toString();
    }

    private boolean boxEmpty(int boxSlot) {
        for (int i = 0; i < 27; i++) if (!boxItem(boxSlot, i).isEmpty()) return false;
        return true;
    }

    // ---- SA3.2 helpers ----

    private int[] cell(int i) {
        return ctx.computeOnClient(mc -> ContainerViews.cellCenter((AbstractContainerScreen<?>) ClientEra.screen(mc), i));
    }

    private List<int[]> cells() {
        List<int[]> out = new java.util.ArrayList<>();
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) out.add(cell(row % 2 == 0 ? row * 9 + col : row * 9 + 8 - col));
        }
        return out;
    }

    /** A real drag: press at {@code from}, move through every point, release; Shift held when asked. */
    private void dragAcross(int[] from, List<int[]> through, boolean shift, int button) {
        double scale = scale();
        hover(from);
        if (shift) ctx.getInput().holdShift();
        ctx.runOnClient(mc -> button(mc, button, true));
        ctx.waitTicks(1);
        for (int[] p : through) {
            ctx.getInput().setCursorPos(p[0] * scale, p[1] * scale);
            ctx.waitTicks(1);
        }
        ctx.runOnClient(mc -> button(mc, button, false));
        if (shift) ctx.getInput().releaseShift();
        idle();
    }

    /**
     * Another inventory mod's swipe (as the one in the PO's report does): every slot of {@code menu.slots} whose
     * rectangle lies under the path is quick-moved through the game's click handling. Returns the hidden slots found.
     */
    private int geometricSwipe(List<int[]> path) {
        return ctx.computeOnClient(mc -> {
            var screen = (AbstractContainerScreen<?>) ClientEra.screen(mc);
            var acc = (ContainerScreenLayoutAccessor) screen;
            var menu = screen.getMenu();
            java.util.Set<Slot> done = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            int hiddenFound = 0;
            for (int[] p : path) {
                int rx = p[0] - acc.qolUnified$layoutLeft();
                int ry = p[1] - acc.qolUnified$layoutTop();
                for (Slot s : menu.slots) {
                    if (rx >= s.x && rx < s.x + 16 && ry >= s.y && ry < s.y + 16 && done.add(s)) {
                        if (ContainerViews.hidden(s)) hiddenFound++;
                        if (s.hasItem()) {
                            mc.gameMode.handleContainerInput(menu.containerId, s.index, 0, ContainerInput.QUICK_MOVE,
                                    mc.player);
                        }
                    }
                }
            }
            return hiddenFound;
        });
    }

    /** Every container input aimed straight at hidden slots, and the ones that reach them from a player slot. */
    private int hiddenInputs() {
        int sent = ctx.computeOnClient(mc -> {
            var menu = mc.player.containerMenu;
            int count = 0;
            int playerSlot = -1;
            for (Slot s : menu.slots) {
                if (s.container == mc.player.getInventory() && s.hasItem()) {
                    playerSlot = s.index;
                    break;
                }
            }
            record In(int button, ContainerInput input) {
            }
            var inputs = List.of(new In(0, ContainerInput.PICKUP), new In(1, ContainerInput.PICKUP),
                    new In(0, ContainerInput.QUICK_MOVE), new In(0, ContainerInput.SWAP), new In(40, ContainerInput.SWAP),
                    new In(2, ContainerInput.CLONE), new In(0, ContainerInput.THROW), new In(1, ContainerInput.THROW),
                    new In(1, ContainerInput.QUICK_CRAFT), new In(0, ContainerInput.PICKUP_ALL));
            for (int slot : new int[] {0, 2, 13, 26}) {
                for (In in : inputs) {
                    mc.gameMode.handleContainerInput(menu.containerId, slot, in.button(), in.input(), mc.player);
                    count++;
                }
            }
            // From a player slot: a quick move would go into the hidden storage, collect-all would gather from it.
            mc.gameMode.handleContainerInput(menu.containerId, playerSlot, 0, ContainerInput.QUICK_MOVE, mc.player);
            mc.gameMode.handleContainerInput(menu.containerId, playerSlot, 0, ContainerInput.PICKUP_ALL, mc.player);
            return count + 2;
        });
        ctx.waitTicks(5);
        return sent;
    }

    /** The parent's storage on the server, slot by slot (item, count and components). */
    private List<String> parentSlots() {
        return server.computeOnServer(sv -> {
            var menu = player(sv).containerMenu;
            List<String> out = new java.util.ArrayList<>();
            if (menu instanceof ChestMenu chest) {
                for (int i = 0; i < chest.getRowCount() * 9; i++) {
                    ItemStack it = menu.getSlot(i).getItem();
                    out.add(it.isEmpty() ? "-" : it.getItem() + "x" + it.getCount() + it.getComponentsPatch());
                }
            }
            return out;
        });
    }

    private boolean chestHas(BlockPos pos, net.minecraft.world.item.Item item) {
        return server.computeOnServer(sv -> {
            var be = (Container) sv.overworld().getBlockEntity(pos);
            for (int i = 0; i < be.getContainerSize(); i++) if (be.getItem(i).is(item)) return true;
            return false;
        });
    }

    /** Moves {@code item} to {@code cell} of the shown box with plain clicks (take, put, put back what was there). */
    private void reorder(int boxSlot, net.minecraft.world.item.Item item, int cell) {
        int at = boxCell(boxSlot, item);
        if (at == cell) return;
        click(cell(at));
        idle();
        click(cell(cell));
        idle();
        if (!serverCarried().isEmpty()) {
            click(cell(at));
            idle();
        }
        check(boxItem(boxSlot, cell).is(item) && serverCarried().isEmpty(), "reordered " + item + " to " + cell);
    }

    private int boxCell(int boxSlot, net.minecraft.world.item.Item item) {
        for (int i = 0; i < 27; i++) if (boxItem(boxSlot, i).is(item)) return i;
        throw new AssertionError("no " + item + " in box " + boxSlot);
    }

    private int inventoryCount(net.minecraft.world.item.Item item) {
        return server.computeOnServer(sv -> player(sv).getInventory().countItem(item));
    }

    private int emptyInventorySlot() {
        return ctx.computeOnClient(mc -> {
            for (Slot s : mc.player.containerMenu.slots) {
                if (s.container == mc.player.getInventory() && !s.hasItem() && s.getContainerSlot() >= 9) return s.index;
            }
            throw new AssertionError("no empty inventory slot");
        });
    }

    /** {imageHeight, drawn rows, topPos} of the open chest screen. */
    private int[] geometry() {
        return ctx.computeOnClient(mc -> {
            var screen = ClientEra.screen(mc);
            return new int[] {((ContainerViewGeometryAccessor) screen).qolUnified$viewImageHeight(),
                    ((unified.qol.mixin.ChestScreenRowsAccessor) screen).qolUnified$rows(),
                    ((ContainerScreenLayoutAccessor) screen).qolUnified$layoutTop()};
        });
    }

    private Map<Integer, List<Integer>> positionsList() {
        return ctx.computeOnClient(mc -> {
            Map<Integer, List<Integer>> out = new java.util.TreeMap<>();
            for (Slot s : mc.player.containerMenu.slots) out.put(s.index, List.of(s.x, s.y));
            return out;
        });
    }

    private Map<Integer, int[]> positions() {
        Map<Integer, int[]> out = new java.util.TreeMap<>() {
            @Override
            public boolean equals(Object o) {
                if (!(o instanceof Map<?, ?> m) || m.size() != size()) return false;
                for (var e : entrySet()) {
                    if (!(m.get(e.getKey()) instanceof int[] v) || !java.util.Arrays.equals(v, e.getValue())) return false;
                }
                return true;
            }
        };
        positionsList().forEach((k, v) -> out.put(k, new int[] {v.get(0), v.get(1)}));
        return out;
    }

    /** Any visible widget of Inventory Sort, by its translation keys or its former compact icon class. */
    private boolean sortControl() {
        return ctx.computeOnClient(mc -> {
            for (var child : ClientEra.screen(mc).children()) {
                if (child instanceof net.minecraft.client.gui.components.AbstractWidget b && EraWidgets.visible(b)
                        && (b.getClass().getName().contains("inventorysort")
                        || b.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                                && t.getKey().startsWith("qol_unified.feature.inventory_sort."))) {
                    return true;
                }
            }
            return false;
        });
    }

    private void setFeature(String id, boolean enabled) {
        on(core -> core.saveAndApply(Map.of(id, core.choices().get(id).withEnabled(enabled))));
        ctx.waitTicks(2);
    }

    private void writeContainerPack() {
        Path dir = ctx.computeOnClient(mc -> mc.getResourcePackDirectory().resolve(PACK));
        var format = net.minecraft.SharedConstants.getCurrentVersion()
                .packVersion(net.minecraft.server.packs.PackType.CLIENT_RESOURCES);
        String version = "[" + format.major() + ", " + format.minor() + "]";
        try {
            Path textures = dir.resolve("assets/minecraft/textures/gui/container");
            java.nio.file.Files.createDirectories(textures);
            java.nio.file.Files.writeString(dir.resolve("pack.mcmeta"), "{\"pack\": {\"description\": \"Unified "
                    + "SA3.2 container texture test\", \"min_format\": " + version + ", \"max_format\": " + version
                    + "}}", java.nio.charset.StandardCharsets.UTF_8);
            var image = new java.awt.image.BufferedImage(256, 256, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            for (int x = 0; x < 256; x++) for (int y = 0; y < 256; y++) image.setRGB(x, y, 0xFFFF00FF);
            javax.imageio.ImageIO.write(image, "png", textures.resolve("generic_54.png").toFile());
        } catch (java.io.IOException e) {
            throw new AssertionError("test resource pack", e);
        }
    }

    private void enablePack(boolean enabled) {
        enablePack(PACK, enabled);
    }

    private void enablePack(String pack, boolean enabled) {
        String id = "file/" + pack;
        ctx.runOnClient(mc -> {
            var packs = mc.getResourcePackRepository();
            packs.reload();
            check(packs.isAvailable(id), "test pack available: " + packs.getAvailableIds());
            if (enabled) packs.addPack(id);
            else packs.removePack(id);
        });
        java.util.concurrent.CompletableFuture<Void> reload = ctx.computeOnClient(mc -> mc.reloadResourcePacks());
        ctx.waitFor(mc -> reload.isDone() && ClientEra.overlay(mc) == null, 1200);
        ctx.waitTicks(5);
    }

    /** Every item the player holds after the menu closed (the inventory only). */
    private Map<String, Integer> totalsClosed() {
        return server.computeOnServer(sv -> {
            ServerPlayer p = player(sv);
            Map<String, Integer> out = new HashMap<>();
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) add(out, p.getInventory().getItem(i));
            var chest = (Container) sv.overworld().getBlockEntity(CHEST);
            for (int i = 0; i < chest.getContainerSize(); i++) add(out, chest.getItem(i));
            add(out, p.containerMenu.getCarried());
            return out;
        });
    }

    private void watch(int slot) {
        ctx.runOnClient(mc -> FrameWatch.watch(slot));
    }

    /** {frames, wrong frames} since {@link #watch}. */
    private int[] unwatch() {
        return ctx.computeOnClient(mc -> FrameWatch.stop());
    }

    /**
     * Every drawn frame of a chest screen while watching: the shown box must be the expected one and the tabs' selected
     * state must match it (SA3.2: no parent grid in between, no tab selected over another view).
     */
    static final class FrameWatch {
        private static boolean installed;
        private static int expected = -2;
        private static int frames;
        private static int wrong;

        static void install() {
            if (installed) return;
            installed = true;
            unified.client.LoaderHooks.get().onScreenInit((mc, screen) -> {
                if (screen instanceof ContainerScreen chest) {
                    unified.client.LoaderHooks.get().screen(screen).afterExtract(g -> frame(chest));
                }
            });
        }

        static void watch(int slot) {
            expected = slot;
        }

        static void reset() {
            frames = 0;
            wrong = 0;
        }

        static int[] stop() {
            int[] out = {frames, wrong};
            expected = -2;
            return out;
        }

        private static void frame(ContainerScreen screen) {
            if (expected == -2) return;
            frames++;
            var v = ContainerViews.active(screen);
            var session = InventoryTabsHooks.session(screen);
            boolean tabs = session != null && session.shown()
                    && session.parentButton().isSelected() == (v == null) && session.visibleButtons().stream()
                            .allMatch(b -> b.isSelected() == (v != null && b.slot() == v.boxSlot()));
            if (v == null || v.boxSlot() != expected || !tabs) {
                if (wrong++ < 3) LOGGER.warn("[inventorytabs] frame {} showed {} (expected {}), tabs consistent {}",
                        frames, v == null ? "the parent" : v.boxSlot(), expected, tabs);
            }
        }
    }

    // ---- Input ----

    private int[] slotCenter(int menuSlot) {
        return ctx.computeOnClient(mc -> {
            var screen = (AbstractContainerScreen<?>) ClientEra.screen(mc);
            var acc = (ContainerScreenLayoutAccessor) screen;
            Slot s = screen.getMenu().getSlot(menuSlot);
            return new int[] {acc.qolUnified$layoutLeft() + s.x + 8, acc.qolUnified$layoutTop() + s.y + 8};
        });
    }

    private int inventorySlotOf(net.minecraft.world.item.Item item) {
        return ctx.computeOnClient(mc -> {
            for (Slot s : mc.player.containerMenu.slots) {
                if (s.container == mc.player.getInventory() && s.getItem().is(item)) return s.index;
            }
            throw new AssertionError("no " + item + " in the inventory");
        });
    }

    private void hover(int[] at) {
        double scale = scale();
        ctx.getInput().setCursorPos(at[0] * scale, at[1] * scale);
        ctx.waitTicks(2);
    }

    private void click(int[] at) {
        hover(at);
        ctx.runOnClient(mc -> button(mc, LEFT, true));
        ctx.runOnClient(mc -> button(mc, LEFT, false));
        ctx.waitTicks(2);
    }

    /**
     * A real mouse button event with the modifiers of the keys held now, as GLFW/SDL would report them. Fabric's test
     * input always reports no modifiers, so vanilla never sees Shift + click from it; the PO's case carries Shift.
     */
    static void button(net.minecraft.client.Minecraft mc, int button, boolean press) {
        int modifiers = HeldKeys.shift() ? 1 : 0;
        ((net.fabricmc.fabric.mixin.client.gametest.input.MouseHandlerAccessor) mc.mouseHandler).invokeOnButton(
                mc.getWindow().handle(), new net.minecraft.client.input.MouseButtonInfo(button, modifiers),
                press ? 1 : 0);
    }

    private void clickWidget(AbstractWidget w) {
        click(new int[] {w.getX() + w.getWidth() / 2, w.getY() + w.getHeight() / 2});
    }

    /** Waits until Shulker Access has nothing in flight, then for vanilla's synchronization. */
    private void idle() {
        ctx.waitFor(mc -> !ShulkerAccessClient.busy() && !ShulkerAccessHooks.gestureRunningForDevelopment(), 400);
        ctx.waitTicks(4);
    }

    private static String outcome() {
        return ShulkerAccessClient.lastForDevelopment() + " " + ShulkerAccessClient.lastStatusForDevelopment();
    }

    private void openByHand(int x) {
        home(x);
        ctx.getInput().pressKey(o -> o.keyUse);
        ctx.waitFor(mc -> ClientEra.screen(mc) instanceof ContainerScreen, 60);
        ctx.waitTicks(10); // SA3.3: tabs appear once the server confirmed interactive access on this parent
    }

    private void close() {
        ctx.runOnClient(mc -> {
            if (ClientEra.screen(mc) != null) ClientEra.screen(mc).onClose();
        });
        ctx.waitTicks(3);
    }

    // ---- Authoritative state ----

    private ServerPlayer player(net.minecraft.server.MinecraftServer sv) {
        return sv.getPlayerList().getPlayers().get(0);
    }

    private ItemStack serverCarried() {
        return server.computeOnServer(sv -> player(sv).containerMenu.getCarried().copy());
    }

    private ItemStack parentItem(int slot) {
        return server.computeOnServer(sv -> player(sv).containerMenu.getSlot(slot).getItem().copy());
    }

    private ItemStack boxItem(int boxSlot, int cell) {
        return server.computeOnServer(sv -> {
            NonNullList<ItemStack> list = NonNullList.withSize(27, ItemStack.EMPTY);
            player(sv).containerMenu.getSlot(boxSlot).getItem()
                    .getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(list);
            return list.get(cell).copy();
        });
    }

    private boolean boxContains(int boxSlot, net.minecraft.world.item.Item item) {
        for (int i = 0; i < 27; i++) {
            if (boxItem(boxSlot, i).is(item)) return true;
        }
        return false;
    }

    /** Every item the player and the open menu hold, nested box contents included, by item and components. */
    private Map<String, Integer> totals() {
        return server.computeOnServer(sv -> {
            ServerPlayer p = player(sv);
            Map<String, Integer> out = new HashMap<>();
            java.util.Set<Container> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            for (Slot s : p.containerMenu.slots) {
                if (seen.add(s.container)) {
                    for (int i = 0; i < s.container.getContainerSize(); i++) add(out, s.container.getItem(i));
                }
            }
            add(out, p.containerMenu.getCarried());
            return out;
        });
    }

    private static void add(Map<String, Integer> out, ItemStack stack) {
        if (stack.isEmpty()) return;
        out.merge(stack.getItem() + " " + stack.getComponentsPatch().forget(t -> t == DataComponents.CONTAINER),
                stack.getCount(), Integer::sum);
        NonNullList<ItemStack> inner = NonNullList.withSize(27, ItemStack.EMPTY);
        stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(inner);
        inner.forEach(i -> add(out, i));
    }

    // ---- Helpers ----

    private void cmd(String command) {
        server.runCommand(command);
    }

    private double scale() {
        return ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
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
    }

    private void on(Consumer<CoreRuntime> action) {
        ctx.runOnClient(mc -> action.accept(QolUnifiedClient.core()));
    }

    private void shot(String name) {
        ctx.takeScreenshot("inventorytabs-" + name);
    }

    private static String at(BlockPos p) {
        return p.getX() + " " + p.getY() + " " + p.getZ();
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
