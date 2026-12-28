package unified.server.runtimetest;

import static unified.server.runtimetest.ServerRuntimeGameTest.LOGGER;
import static unified.server.runtimetest.ServerRuntimeGameTest.check;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Items;
import unified.client.HeldKeys;
import unified.client.era.ClientEra;
import unified.qol.core.gui.ContainerViews;
import unified.qol.feature.inventorytabs.InventoryTabsHooks;
import unified.qol.feature.shulkeraccess.ShulkerAccessClient;

/**
 * SA3.2 on a real Paper 26.3 server (inventory-tabs-v1.md SA3.2, SA32-PAPER): the input path of the PO's report. A
 * Shulker Box shown from a Paper chest is read-only (Paper has no Shulker Access before SA4); real Shift + left drag
 * across the shown cells, Shift + drag from the player's inventory, right drag, double-click, number keys, drop,
 * offhand, the wheel, a geometric swipe over {@code menu.slots} like the inventory mod in the report, and inputs
 * addressed straight at hidden slots must leave the parent chest exactly unchanged on the server, send no click packet
 * for a hidden slot and keep the box shown with its lock. The parent's own grid stays vanilla's.
 */
final class PaperTabsScenario {
    private static final String BOX = "minecraft:blue_shulker_box[container=[{slot:0,item:{id:\"minecraft:diamond_sword\","
            + "count:1}},{slot:1,item:{id:\"minecraft:stone\",count:5}}]]";
    private final PaperScenario base;
    private final ServerProcess paper;

    PaperTabsScenario(PaperScenario base) {
        this.base = base;
        this.paper = base.paper;
    }

    void run() {
        var ctx = base.ctx;
        ctx.runOnClient(mc -> {
            try {
                unified.settings.api.ExperimentalFeatures.setEnabled(true);
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
        paper.command("gamemode survival @a");
        paper.runChecked("setblock 0 100 2 chest[facing=north]");
        paper.runChecked("item replace block 0 100 2 container.0 with " + BOX);
        paper.runChecked("item replace block 0 100 2 container.4 with minecraft:white_shulker_box");
        paper.runChecked("item replace block 0 100 2 container.9 with minecraft:iron_ingot 40");
        paper.runChecked("item replace block 0 100 2 container.13 with minecraft:flint 7");
        paper.runChecked("clear @a");
        paper.runChecked("item replace entity @a inventory.0 with minecraft:apple 3");
        paper.runChecked("item replace entity @a inventory.1 with minecraft:flint 5");
        paper.runChecked("item replace entity @a hotbar.0 with minecraft:cobblestone 16");
        ctx.waitTicks(10);
        List<String> before = parent();
        check(before.toString().contains("diamond_sword") && before.toString().contains("iron_ingot"),
                "paper: the parent chest before " + before);
        open();
        // SA3.3: Paper has no Shulker Access before SA4, so Inventory Tabs offers nothing there: no tab, no quick
        // button. Shulker Preview stays available.
        ctx.waitTicks(20);
        check(ctx.computeOnClient(mc -> InventoryTabsHooks.session(ClientEra.screen(mc)) == null
                || !InventoryTabsHooks.session(ClientEra.screen(mc)).shown()), "paper without SA4: no tab");
        check(!ctx.computeOnClient(mc -> InventoryTabsHooks.quickButtonForDevelopment(
                (AbstractContainerScreen<?>) ClientEra.screen(mc), 0)), "paper without SA4: no quick button");
        check(ctx.computeOnClient(mc -> unified.qol.QolUnifiedClient.core().lifecycle().state("shulker_preview")
                == unified.qol.core.FeatureState.ACTIVE), "paper without SA4: Shulker Preview stays available");
        hover(slotCenter(0));
        ctx.takeScreenshot("sa33-paper-no-tabs-preview");
        check(before.equals(parent()), "paper without SA4: nothing written");
        // Defense in depth (SA3.2): even if a box were ever presented there, the read-only input path must hold. The
        // development switch presents the view without access, which no release path can do.
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitTicks(5);
        ctx.runOnClient(mc -> ContainerViews.presentWithoutAccessForDevelopment(true));
        open();
        // The parent's own grid is vanilla's: a click takes the iron and puts it back.
        click(slotCenter(9), false);
        check(carried().is(Items.IRON_INGOT), "paper: a vanilla click on the parent grid takes the stack");
        click(slotCenter(9), false);
        check(carried().isEmpty() && before.equals(parent()), "paper: and puts it back");
        selectTab();
        check(ctx.computeOnClient(mc -> unified.qol.feature.inventorytabs.InventoryTabsHooks.session(ClientEra.screen(mc))
                != null), "paper: tabs shown");
        check(ctx.computeOnClient(mc -> ContainerViews.active((AbstractContainerScreen<?>) ClientEra.screen(mc)) != null),
                "paper: the box is shown in place of the chest grid");
        check(!ctx.computeOnClient(mc -> unified.qol.feature.shulkeraccess.ShulkerAccessHooks.access(0)
                == ContainerViews.Access.WRITABLE), "paper: read-only before SA4");
        ctx.runOnClient(mc -> ContainerViews.resetForDevelopment());
        long sentActions = ctx.computeOnClient(mc -> ShulkerAccessClient.sentActionsForDevelopment());
        ctx.takeScreenshot("sa32-paper-read-only-view");

        // The PO's gesture: Shift + left drag across the shown cells, then from the player's inventory across them.
        drag(cell(0), cells(), true, InputConstants.MOUSE_BUTTON_LEFT);
        check(before.equals(parent()), "paper: Shift + left drag across the cells left the parent unchanged");
        drag(slotCenter(playerSlot(Items.APPLE)), cells(), true, InputConstants.MOUSE_BUTTON_LEFT);
        check(before.equals(parent()), "paper: Shift + drag from the player's inventory left the parent unchanged");
        // Plain left drag and right drag with a stack on the cursor (vanilla's distribution).
        click(slotCenter(playerSlot(Items.FLINT)), false);
        drag(cell(10), cells(), false, InputConstants.MOUSE_BUTTON_LEFT);
        drag(cell(10), cells(), false, InputConstants.MOUSE_BUTTON_RIGHT);
        if (!carried().isEmpty()) click(slotCenter(playerSlot(Items.FLINT) >= 0 ? playerSlot(Items.FLINT)
                : emptyPlayerSlot()), false);
        check(carried().isEmpty(), "paper: the cursor is back in the player's inventory");
        // Shift + click and double-click on cells and on a player stack.
        for (int c : new int[] {0, 1, 9, 13}) click(cell(c), true);
        int[] apple = slotCenter(playerSlot(Items.APPLE));
        click(apple, false);
        click(apple, false);
        click(apple, true);
        click(apple, true);
        if (!carried().isEmpty()) click(slotCenter(playerSlot(Items.APPLE) >= 0 ? playerSlot(Items.APPLE)
                : emptyPlayerSlot()), false);
        // Keys and the wheel over a cell.
        hover(cell(0));
        ctx.getInput().pressKey(InputConstants.KEY_1);
        ctx.getInput().pressKey(o -> o.keyDrop);
        ctx.getInput().pressKey(o -> o.keySwapOffhand);
        ctx.getInput().scroll(1);
        ctx.getInput().scroll(-1);
        ctx.waitTicks(10);
        check(before.equals(parent()), "paper: keys, double-click and the wheel left the parent unchanged");
        // The inventory mod's swipe over menu.slots, and inputs addressed straight at hidden slots.
        int hiddenUnderPath = ctx.computeOnClient(mc -> {
            var screen = (AbstractContainerScreen<?>) ClientEra.screen(mc);
            var acc = (unified.qol.mixin.ContainerScreenLayoutAccessor) screen;
            int found = 0;
            for (Slot s : screen.getMenu().slots) {
                for (int i = 0; i < 27; i++) {
                    int[] c = ContainerViews.cellCenter(screen, i);
                    int rx = c[0] - acc.qolUnified$layoutLeft();
                    int ry = c[1] - acc.qolUnified$layoutTop();
                    if (rx >= s.x && rx < s.x + 16 && ry >= s.y && ry < s.y + 16) {
                        if (ContainerViews.hidden(s)) found++;
                        if (s.hasItem()) mc.gameMode.handleContainerInput(screen.getMenu().containerId, s.index, 0,
                                ContainerInput.QUICK_MOVE, mc.player);
                    }
                }
            }
            return found;
        });
        check(hiddenUnderPath == 0, "paper: a geometric swipe finds no hidden slot under the cells");
        ctx.runOnClient(mc -> {
            var menu = mc.player.containerMenu;
            for (int slot : new int[] {0, 4, 9, 13}) {
                for (var input : ContainerInput.values()) {
                    mc.gameMode.handleContainerInput(menu.containerId, slot, input == ContainerInput.SWAP ? 0 : 0, input,
                            mc.player);
                }
            }
            mc.gameMode.handleContainerInput(menu.containerId, playerIndex(mc, Items.COBBLESTONE), 0,
                    ContainerInput.QUICK_MOVE, mc.player);
            mc.gameMode.handleContainerInput(menu.containerId, playerIndex(mc, Items.COBBLESTONE), 0,
                    ContainerInput.PICKUP_ALL, mc.player);
        });
        ctx.waitTicks(20);
        long blocked = ctx.computeOnClient(mc -> ContainerViews.blockedInputsForDevelopment());
        var clicks = ctx.computeOnClient(mc -> ContainerViews.sentClicksForDevelopment());
        LOGGER.info("[server-runtime] SA3.2 paper: {} inputs dropped; click packets while shown: {}", blocked, clicks);
        for (String line : clicks) {
            String[] parts = line.split(" ");
            check(line.endsWith("BLOCKED") || Integer.parseInt(parts[1]) >= 27 && !parts[0].equals("QUICK_MOVE")
                    && !parts[0].equals("PICKUP_ALL"), "paper: no click packet for the hidden parent: " + line);
        }
        check(blocked > 0, "paper: hidden-slot inputs were dropped before prediction");
        check(sentActions == ctx.computeOnClient(mc -> ShulkerAccessClient.sentActionsForDevelopment()),
                "paper: read-only, no Shulker Access request sent");
        List<String> after = parent();
        check(before.equals(after), "paper: the parent chest is exactly unchanged on the server: " + before + " / "
                + after);
        check(ctx.computeOnClient(mc -> ContainerViews.active((AbstractContainerScreen<?>) ClientEra.screen(mc)) != null),
                "paper: the box stays shown");
        hover(cell(0));
        ctx.takeScreenshot("sa32-paper-read-only-after");
        // Two-stage Escape, then the parent grid is vanilla's again.
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc) instanceof AbstractContainerScreen<?> s
                && ContainerViews.active(s) == null && InventoryTabsHooks.session(s).parentButton().isSelected()),
                "paper: the first Escape returns to the parent and selects its tab");
        click(slotCenter(13), false);
        check(carried().is(Items.FLINT), "paper: the parent grid takes real clicks again");
        click(slotCenter(13), false);
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc) == null) && before.equals(parent()),
                "paper: the second Escape closes; the parent is exactly what it was");
        ctx.runOnClient(mc -> ContainerViews.presentWithoutAccessForDevelopment(false));
        LOGGER.info("[server-runtime] SA3.2 paper read-only input path verified");
    }

    // ---- helpers ----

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

    private List<String> parent() {
        List<String> out = new ArrayList<>(paper.runChecked("data get block 0 100 2 Items"));
        out.removeIf(l -> !l.contains("has the following block data"));
        return out;
    }

    private void open() {
        base.ctx.getInput().pressKey(options -> options.keyUse);
        base.ctx.waitFor(mc -> mc.player.containerMenu instanceof ChestMenu chest
                && !chest.getSlot(0).getItem().isEmpty(), 200);
        base.ctx.waitTicks(10);
    }

    private void selectTab() {
        var ctx = base.ctx;
        ctx.waitFor(mc -> InventoryTabsHooks.session(ClientEra.screen(mc)) != null
                && InventoryTabsHooks.session(ClientEra.screen(mc)).shown(), 200);
        int[] tab = ctx.computeOnClient(mc -> {
            var b = InventoryTabsHooks.session(ClientEra.screen(mc)).visibleButtons().getFirst();
            return new int[] {b.getX() + b.getWidth() / 2, b.getY() + b.getHeight() / 2};
        });
        click(tab, false);
        ctx.waitTicks(10);
    }

    private net.minecraft.world.item.ItemStack carried() {
        return base.ctx.computeOnClient(mc -> mc.player.containerMenu.getCarried().copy());
    }

    private int[] cell(int i) {
        return base.ctx.computeOnClient(mc -> ContainerViews.cellCenter((AbstractContainerScreen<?>) ClientEra.screen(mc), i));
    }

    private List<int[]> cells() {
        List<int[]> out = new ArrayList<>();
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) out.add(cell(row % 2 == 0 ? row * 9 + col : row * 9 + 8 - col));
        }
        return out;
    }

    private int[] slotCenter(int menuSlot) {
        return base.ctx.computeOnClient(mc -> {
            var screen = (AbstractContainerScreen<?>) ClientEra.screen(mc);
            var acc = (unified.qol.mixin.ContainerScreenLayoutAccessor) screen;
            Slot s = screen.getMenu().getSlot(menuSlot);
            return new int[] {acc.qolUnified$layoutLeft() + s.x + 8, acc.qolUnified$layoutTop() + s.y + 8};
        });
    }

    private int playerSlot(net.minecraft.world.item.Item item) {
        return base.ctx.computeOnClient(mc -> playerIndex(mc, item));
    }

    private static int playerIndex(net.minecraft.client.Minecraft mc, net.minecraft.world.item.Item item) {
        for (Slot s : mc.player.containerMenu.slots) {
            if (s.container == mc.player.getInventory() && s.getItem().is(item)) return s.index;
        }
        return -1;
    }

    private int emptyPlayerSlot() {
        return base.ctx.computeOnClient(mc -> {
            for (Slot s : mc.player.containerMenu.slots) {
                if (s.container == mc.player.getInventory() && !s.hasItem()) return s.index;
            }
            throw new AssertionError("no empty player slot");
        });
    }

    private double scale() {
        return base.ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
    }

    private void hover(int[] at) {
        double scale = scale();
        base.ctx.getInput().setCursorPos(at[0] * scale, at[1] * scale);
        base.ctx.waitTicks(2);
    }

    private void click(int[] at, boolean shift) {
        hover(at);
        if (shift) base.ctx.getInput().holdShift();
        base.ctx.runOnClient(mc -> button(mc, InputConstants.MOUSE_BUTTON_LEFT, true));
        base.ctx.runOnClient(mc -> button(mc, InputConstants.MOUSE_BUTTON_LEFT, false));
        if (shift) base.ctx.getInput().releaseShift();
        base.ctx.waitTicks(8);
    }

    private void drag(int[] from, List<int[]> through, boolean shift, int button) {
        var ctx = base.ctx;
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
        ctx.waitTicks(10);
    }
}
