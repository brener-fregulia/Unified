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
import unified.qol.mixin.ContainerScreenLayoutAccessor;
import unified.qol.mixin.ContainerScreenTabsAccessor;

/**
 * Inventory Tabs SA3.1 on the integrated host (inventory-tabs-v1.md SA3.1, AT2-TABS): the parent first, one tab per
 * Shulker Box stored in the parent in storage order, none for the player's own boxes; a box shown in place of the
 * parent's grid with every parent slot hidden from input; the quick-access button; Escape; source removal and
 * replacement; Inventory Search's stable parent total and box marks; a double chest with 54 boxes and paging; Shulker
 * Access operations through the view with exact authoritative conservation; GUI scales, Portuguese and the
 * experimental gate. Where Lithium backs a hopper-fed chest the view stays read-only and nothing is written.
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
    private static final String SWORD_BOX = "minecraft:red_shulker_box[custom_name=\"Tools\",container=["
            + "{slot:0,item:{id:\"minecraft:diamond_sword\",count:1}},{slot:4,item:{id:\"minecraft:dirt\",count:7}}]]";
    private static final String STONE_BOX = "minecraft:blue_shulker_box[container=[{slot:0,item:{id:\"minecraft:stone\","
            + "count:5}}]]";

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
            order();
            hiddenParentSlots();
            operations();
            quickAccess();
            escapeAndSwitch();
            removalAndReplacement();
            search();
            doubleChest();
            barrelAndEnder();
            lithium();
            smallScreens();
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

    /** Hidden parent slots draw nothing and take no click, drag, key or wheel; the view shows exactly 27 cells. */
    private void hiddenParentSlots() {
        openByHand(0);
        selectTab(5);
        check(ctx.computeOnClient(mc -> {
            var menu = (ChestMenu) mc.player.containerMenu;
            for (int i = 0; i < 27; i++) {
                if (menu.getSlot(i).isActive()) return false;
            }
            return menu.getSlot(27).isActive(); // the player's inventory stays usable
        }), "every parent slot inactive, the player's inventory active");
        var before = totals();
        // Hotbar key and drop key over the region, then the wheel: nothing moves.
        hover(slotCenter(0));
        ctx.getInput().pressKey(InputConstants.KEY_1);
        ctx.getInput().pressKey(o -> o.keyDrop);
        ctx.getInput().scroll(1);
        ctx.waitTicks(4);
        check(before.equals(totals()), "no key or wheel reached a hidden slot");
        shot("view");
        close();
    }

    /** Every Shulker Access operation through the view, conserving every item exactly (authoritative state). */
    private void operations() {
        openByHand(0);
        selectTab(2);
        var before = totals();
        ItemStack sword = boxItem(2, 0);
        click(slotCenter(0)); // take the sword from cell 0
        idle();
        check(ItemStack.matches(serverCarried(), sword) && boxItem(2, 0).isEmpty(), "extract through the view; "
                + outcome());
        click(slotCenter(0)); // insert it back into cell 0
        idle();
        check(serverCarried().isEmpty() && ItemStack.matches(boxItem(2, 0), sword), "insert; " + outcome());
        click(slotCenter(0));
        idle();
        click(slotCenter(4)); // swap the sword with the dirt in cell 4
        idle();
        check(serverCarried().is(net.minecraft.world.item.Items.DIRT) && ItemStack.matches(boxItem(2, 4), sword),
                "swap; " + outcome());
        click(slotCenter(4)); // swap back
        idle();
        click(slotCenter(0)); // and insert the sword where it was
        idle();
        check(serverCarried().isEmpty() && ItemStack.matches(boxItem(2, 0), sword), "reverse swap and insert; "
                + outcome());
        ctx.getInput().holdShift();
        click(slotCenter(0)); // Shift + click: quick move out to the player's inventory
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

    private void escapeAndSwitch() {
        openByHand(0);
        selectTab(5);
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof ContainerScreen) && viewSlot() < 0,
                "Escape returned to the parent first");
        selectTab(13);
        clickWidget(ctx.computeOnClient(mc -> session(mc).parentButton()));
        check(viewSlot() < 0, "the parent tab restores the parent grid");
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> mc.gui.screen() == null), "a second Escape closes the menu");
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
        click(slotCenter(0)); // take the stone: the token is now bound to this exact box
        idle();
        click(slotCenter(0)); // and put it back; the next token is held for the same source
        idle();
        var before = totals();
        // Vanilla sends nothing for an identical replacement, so the view cannot see it; the server's token is bound
        // to the replaced stack and must refuse it. A fresh gesture then acts on the new box.
        cmd("item replace block " + at(CHEST) + " container.5 with " + STONE_BOX);
        ctx.waitTicks(4);
        click(slotCenter(0));
        idle();
        check(ShulkerAccessClient.lastForDevelopment() == ShulkerAccessClient.Last.REFUSED
                && serverCarried().isEmpty() && before.equals(totals()),
                "an identical replacement does not inherit the transaction identity: " + outcome());
        click(slotCenter(0));
        idle();
        check(serverCarried().is(net.minecraft.world.item.Items.STONE), "a fresh gesture acts on the new box; "
                + outcome());
        click(slotCenter(0));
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

    /** 54 boxes: paging keeps the parent first; the 27-cell view blanks rows 4–6, which take no input. */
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
        var before = totals();
        click(slotCenter(40)); // a blanked row: no cell, no hidden slot
        idle();
        check(before.equals(totals()) && serverCarried().isEmpty(), "the blanked rows take no input");
        shot("double-chest");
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
        click(slotCenter(0));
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
            click(slotCenter(0));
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

    /** GUI scales 3 and 4 in a small window: a row above or hidden, never overlapping anything. */
    private void smallScreens() {
        ctx.runOnClient(mc -> mc.getWindow().setWindowed(1280, 720));
        ctx.waitTicks(5);
        for (int scale : new int[] {3, 4}) {
            guiScale(scale);
            openByHand(-3);
            LOGGER.info("[inventorytabs] double chest at GUI scale {}: {} ({} slots)", scale,
                    session().placement().side(), session().placement().capacity());
            if (session().shown()) noOverlap("scale " + scale);
            if (scale == 4) shot("scale-4");
            close();
        }
        ctx.getInput().resizeWindow(1920, 1080);
        guiScale(2);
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
            for (AbstractWidget b : tabs) {
                check(b.getX() >= 0 && b.getY() >= 0 && b.getRight() <= screen.width, what + ": tab on screen");
                check(b.getBottom() <= acc.qolUnified$tabsTop(), what + ": tab above the container");
                for (var child : screen.children()) {
                    if (child instanceof AbstractWidget w && EraWidgets.visible(w) && !(w instanceof TabButton)) {
                        check(!(b.getX() < w.getRight() && w.getX() < b.getRight() && b.getY() < w.getBottom()
                                && w.getY() < b.getBottom()), what + ": tab overlaps " + w.getClass().getSimpleName());
                    }
                }
            }
        });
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
        ctx.getInput().pressMouse(LEFT);
        ctx.waitTicks(2);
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
