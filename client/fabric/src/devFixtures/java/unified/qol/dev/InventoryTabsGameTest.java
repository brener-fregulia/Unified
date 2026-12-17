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
import java.nio.file.Path;
import net.minecraft.world.inventory.ContainerInput;
import unified.qol.core.era.SlotLookup;
import unified.qol.mixin.ContainerScreenLayoutAccessor;
import unified.qol.mixin.ContainerScreenSlotsAccessor;
import unified.qol.mixin.ContainerScreenTabsAccessor;
import unified.qol.mixin.ContainerViewGeometryAccessor;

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
    private static final String SWORD_BOX = "minecraft:red_shulker_box[custom_name=\"Tools\",container=["
            + "{slot:0,item:{id:\"minecraft:diamond_sword\",count:1}},{slot:4,item:{id:\"minecraft:dirt\",count:7}}]]";
    private static final String STONE_BOX = "minecraft:blue_shulker_box[container=[{slot:0,item:{id:\"minecraft:stone\","
            + "count:5}}]]";
    /** 26 cells of dirt and 60 cobblestone: 4 more cobblestone fit, then nothing (partial, then refused). */
    private static final String NEARLY_FULL_BOX = nearlyFull();
    private static final String PACK = "unified-sa32-container-pack";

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
            world.getConnection().waitForChunksRender();
            cmd("gamemode survival @a");
            cmd("difficulty peaceful");
            cmd("gamerule randomTickSpeed 0");
            cmd("fill -6 99 -6 8 99 12 stone");
            cmd("fill -6 100 -6 8 104 12 air");
            build();
            ctx.getInput().resizeWindow(1920, 1080);
            guiScale(2);
            ctx.runOnClient(mc -> FrameWatch.install());
            order();
            hiddenParentSlots();
            parentUnchanged();
            leakage(false);
            operations();
            leakage(true);
            selectionConsistency();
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
            portuguese();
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
            var screen = (AbstractContainerScreen<?>) mc.gui.screen();
            for (int i = 0; i < 27; i++) {
                int[] c = ContainerViews.cellCenter(screen, i);
                if (SlotLookup.at((ContainerScreenSlotsAccessor) screen, c[0], c[1]) != null) return false;
            }
            return true;
        }), "no slot under any shown cell (hit testing)");
        var before = totals();
        var parent = parentSlots();
        hover(cell(0));
        ctx.getInput().pressKey(InputConstants.KEY_1);
        ctx.getInput().pressKey(o -> o.keyDrop);
        ctx.getInput().pressKey(o -> o.keySwapOffhand);
        ctx.getInput().scroll(1);
        ctx.waitTicks(4);
        check(before.equals(totals()) && parent.equals(parentSlots()), "no key or wheel reached a hidden slot");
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
                + serverCarried() + " screen " + ctx.computeOnClient(mc -> String.valueOf(mc.gui.screen())) + " view "
                + ctx.computeOnClient(mc -> mc.gui.screen() instanceof AbstractContainerScreen<?> sc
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
        if (!writable) setFeature("shulker_access", false);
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
                    && boxContains(2, net.minecraft.world.item.Items.DIRT), "writable: the box restored");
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
        if (!writable) setFeature("shulker_access", true);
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
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof ContainerScreen) && viewSlot() < 0,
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
        check(ctx.computeOnClient(mc -> mc.gui.screen() == null), "Escape on the parent closes the menu");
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
        check(ctx.computeOnClient(mc -> mc.gui.screen() == null) && before.equals(totalsClosed()),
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
        int screenHeight = ctx.computeOnClient(mc -> mc.gui.screen().height);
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
        click(slotCenter(inventorySlotOf(net.minecraft.world.item.Items.APPLE)));
        idle();
        check(serverCarried().is(net.minecraft.world.item.Items.APPLE), "the moved player slot takes a real click");
        click(slotCenter(54 + 0));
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
        selectTab(7);
        check(viewSlot() == 7, "a barrel box shown");
        close();
        cmd("setblock " + at(ENDER) + " ender_chest");
        cmd("item replace entity @a enderchest.4 with " + SWORD_BOX);
        openByHand(6);
        check(session().boxes().size() == 1 && session().boxes().get(0).slot() == 4, "the Ender Chest's box tab");
        selectTab(4);
        shot("ender-chest");
        close();
    }

    /** With Lithium the hopper-fed chest is refused read-only: the view shows, nothing is written. */
    private void lithium() {
        cmd("setblock " + at(HOPPER_CHEST) + " chest[facing=north]");
        cmd("item replace block " + at(HOPPER_CHEST) + " container.1 with " + SWORD_BOX);
        cmd("setblock " + at(HOPPER_CHEST.above()) + " hopper[facing=down]");
        cmd("item replace block " + at(HOPPER_CHEST.above()) + " container.0 with minecraft:gravel 2");
        ctx.waitTicks(30);
        openByHand(4);
        selectTab(1);
        var before = totals();
        click(cell(0));
        idle();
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
        LOGGER.info("[inventorytabs] hopper-fed chest backing {} (lithium {}): {}", backing, lithium, outcome());
        if (backing.endsWith("NonNullList")) {
            check(ItemStack.matches(serverCarried(), new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD)),
                    "vanilla backing: extract through the view");
            click(cell(0));
            idle();
        } else {
            check(before.equals(totals()) && serverCarried().isEmpty()
                    && ShulkerAccessClient.lastForDevelopment() == ShulkerAccessClient.Last.REFUSED,
                    "unqualified backing: read-only, nothing written; " + outcome());
            shot("lithium-read-only");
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
            var acc = (ContainerScreenLayoutAccessor) mc.gui.screen();
            var geo = (ContainerViewGeometryAccessor) mc.gui.screen();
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

    /** Storage sorting never runs on a hidden parent; the compact controls stay inside the image (SA3.2). */
    private void sorting() {
        on(core -> core.saveAndApply(Map.of("inventory_sort", core.choices().get("inventory_sort")
                .withSettings(core.choices().get("inventory_sort").settings().with("storage_key", "k")))));
        openByHand(0);
        check(sortControl("sort_storage") && sortControl("sort_player"), "compact sort controls in the parent view");
        noRowAboveForSort();
        selectTab(2);
        check(!sortControl("sort_storage") && sortControl("sort_player"),
                "with a box shown the storage control is not offered");
        var parent = parentSlots();
        var before = totals();
        ctx.getInput().pressKey(InputConstants.KEY_K);
        ctx.waitTicks(30);
        check(parent.equals(parentSlots()) && before.equals(totals()), "the storage key never sorts the hidden parent");
        shot("sort-controls-view");
        close();
        on(core -> core.saveAndApply(Map.of("inventory_sort", core.choices().get("inventory_sort")
                .withSettings(core.choices().get("inventory_sort").settings().with("storage_key", "off")))));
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
        return mc.gui.screen() == null ? null : InventoryTabsHooks.session(mc.gui.screen());
    }

    private int viewSlot() {
        return ctx.computeOnClient(mc -> mc.gui.screen() instanceof AbstractContainerScreen<?> s
                && ContainerViews.active(s) != null ? ContainerViews.active(s).boxSlot() : -1);
    }

    /** Clicks the box's tab, paging until it is visible. */
    private void selectTab(int slot) {
        for (int i = 0; i < 30 && viewSlot() != slot; i++) {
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
            var screen = mc.gui.screen();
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
            var screen = (AbstractContainerScreen<?>) mc.gui.screen();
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
            var s = ((InventorySearchHolder) mc.gui.screen()).qolUnified$searchSession();
            ((EditBox) s.fieldWidget()).setValue(text);
        });
        ctx.waitTicks(3);
    }

    private long searchUnits() {
        return ctx.computeOnClient(mc -> ((InventorySearchHolder) mc.gui.screen()).qolUnified$searchSession()
                .matches().totals().units());
    }

    // ---- SA3.2 helpers ----

    private int[] cell(int i) {
        return ctx.computeOnClient(mc -> ContainerViews.cellCenter((AbstractContainerScreen<?>) mc.gui.screen(), i));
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
            var screen = (AbstractContainerScreen<?>) mc.gui.screen();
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
            var screen = mc.gui.screen();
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

    private boolean sortControl(String key) {
        return ctx.computeOnClient(mc -> {
            for (var child : mc.gui.screen().children()) {
                if (child instanceof net.minecraft.client.gui.components.AbstractButton b && EraWidgets.visible(b)
                        && b.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                        && t.getKey().equals("qol_unified.feature.inventory_sort." + key)) {
                    return true;
                }
            }
            return false;
        });
    }

    /** The sort controls sit inside the container image: no row of large buttons above it (SA3.2). */
    private void noRowAboveForSort() {
        ctx.runOnClient(mc -> {
            var acc = (ContainerScreenLayoutAccessor) mc.gui.screen();
            for (var child : mc.gui.screen().children()) {
                if (child instanceof net.minecraft.client.gui.components.AbstractButton b && EraWidgets.visible(b)
                        && b.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                        && t.getKey().startsWith("qol_unified.feature.inventory_sort.")) {
                    check(b.getWidth() <= 10 && b.getY() >= acc.qolUnified$layoutTop(), "compact sort control "
                            + t.getKey() + " at " + b.getX() + "," + b.getY() + " size " + b.getWidth());
                }
            }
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
        String id = "file/" + PACK;
        ctx.runOnClient(mc -> {
            var packs = mc.getResourcePackRepository();
            packs.reload();
            check(packs.isAvailable(id), "test pack available: " + packs.getAvailableIds());
            if (enabled) packs.addPack(id);
            else packs.removePack(id);
        });
        java.util.concurrent.CompletableFuture<Void> reload = ctx.computeOnClient(mc -> mc.reloadResourcePacks());
        ctx.waitFor(mc -> reload.isDone() && mc.gui.overlay() == null, 1200);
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
            net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
                if (screen instanceof ContainerScreen chest) {
                    unified.qol.core.era.EraGui.afterScreen(screen, (sc, g) -> frame(chest));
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
            boolean tabs = session == null || !session.shown()
                    || session.parentButton().isSelected() == (v == null) && session.visibleButtons().stream()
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
            var screen = (AbstractContainerScreen<?>) mc.gui.screen();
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
        int modifiers = mc.hasShiftDown() ? 1 : 0;
        ((net.fabricmc.fabric.mixin.client.gametest.input.MouseHandlerAccessor) mc.mouseHandler).invokeOnButton(
                mc.getWindow().handle(), new net.minecraft.client.input.MouseButtonInfo(button, modifiers),
                press ? 1 : 0);
    }

    private void clickWidget(AbstractWidget w) {
        click(new int[] {w.getX() + w.getWidth() / 2, w.getY() + w.getHeight() / 2});
    }

    /** Waits until Shulker Access has nothing in flight, then for vanilla's synchronization. */
    private void idle() {
        ctx.waitFor(mc -> !ShulkerAccessClient.busy(), 200);
        ctx.waitTicks(4);
    }

    private static String outcome() {
        return ShulkerAccessClient.lastForDevelopment() + " " + ShulkerAccessClient.lastStatusForDevelopment();
    }

    private void openByHand(int x) {
        home(x);
        ctx.getInput().pressKey(o -> o.keyUse);
        ctx.waitFor(mc -> mc.gui.screen() instanceof ContainerScreen, 60);
        ctx.waitTicks(4);
    }

    private void close() {
        ctx.runOnClient(mc -> {
            if (mc.gui.screen() != null) mc.gui.screen().onClose();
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
        ctx.waitFor(mc -> reload.isDone() && mc.gui.overlay() == null, 1200);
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
