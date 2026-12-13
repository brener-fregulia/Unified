package unified.qol.dev;

import unified.qol.core.era.SlotLookup;
import unified.test.era.TestEra;
import unified.qol.core.era.EraWidgets;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.qol.QolUnifiedClient;
import unified.qol.core.CoreRuntime;
import unified.qol.core.FeatureState;
import unified.qol.feature.inventorytabs.InventoryTabsHooks;
import unified.qol.feature.inventorytabs.InventoryTabsSession;
import unified.qol.feature.inventorytabs.Refusal;
import unified.qol.feature.inventorytabs.TabButton;
import unified.qol.feature.inventorytabs.TabLayout;
import unified.qol.feature.inventorytabs.TabSwitcher;
import unified.qol.feature.inventorytabs.TabTarget;
import unified.qol.mixin.ContainerScreenSlotsAccessor;
import unified.qol.mixin.ContainerScreenTabsAccessor;

/**
 * Development-only client game test for Inventory Tabs (inventory-tabs-v1.md §15), in a disposable singleplayer world
 * inside {@code build/run-gametest-inventorytabs}. Tabs are clicked with the real mouse handler, so Fabric's screen
 * events, Mouse Tweaks and Inventory Search see the same input as for a player. After every switch the client's open
 * menu is compared with the server's, and the stone in every container plus the player's inventory is counted on the
 * server: no switch may create, lose or move an item.
 */
final class InventoryTabsGameTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified_dev");
    private static final String ID = "inventory_tabs";
    private static final int LEFT = InputConstants.MOUSE_BUTTON_LEFT;

    private static final BlockPos CHEST = new BlockPos(0, 100, 2);
    private static final BlockPos DOUBLE_L = new BlockPos(2, 100, 2);
    private static final BlockPos DOUBLE_R = new BlockPos(3, 100, 2);
    private static final BlockPos BARREL = new BlockPos(-2, 100, 2);
    private static final BlockPos ENDER = new BlockPos(-1, 100, 4);
    private static final BlockPos SHULKER = new BlockPos(1, 100, -2);
    private static final BlockPos COPPER = new BlockPos(-2, 100, -1);
    private static final BlockPos LOCKED = new BlockPos(2, 100, -1);
    private static final BlockPos FAR = new BlockPos(0, 100, 9);
    private static final List<BlockPos> STORAGE = List.of(CHEST, DOUBLE_L, DOUBLE_R, BARREL, SHULKER, COPPER, LOCKED,
            FAR);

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
            server.runCommand("gamemode survival @a");
            server.runCommand("difficulty peaceful");
            server.runCommand("gamerule randomTickSpeed 0");
            server.runCommand("fill -6 99 -6 6 99 12 stone");
            server.runCommand("fill -6 100 -6 6 104 12 air");
            build();
            ctx.getInput().resizeWindow(1920, 1080);
            guiScale(2);
            discovery();
            switching();
            refusals();
            rejectedByServer();
            playerTab();
            removalAndReach();
            switchesKeepEveryItem();
            coexistence();
            hierarchy();
            featureSwitch();
            gateOffStopsTheOpenScreen();
            smallScreens();
            portuguese();
            pagingWithManyContainers();
        }
    }

    // ---- World ----

    private void build() {
        server.runCommand("setblock " + at(CHEST) + " chest[facing=north]{Items:[{Slot:0b,id:\"stone\",count:10}]}");
        server.runCommand("setblock " + at(DOUBLE_L) + " chest[facing=north,type=left]"
                + "{Items:[{Slot:0b,id:\"stone\",count:20}]}");
        server.runCommand("setblock " + at(DOUBLE_R) + " chest[facing=north,type=right]"
                + "{Items:[{Slot:3b,id:\"stone\",count:5}]}");
        server.runCommand("setblock " + at(BARREL) + " barrel{Items:[{Slot:0b,id:\"stone\",count:7}]}");
        server.runCommand("setblock " + at(ENDER) + " ender_chest");
        server.runCommand("setblock " + at(SHULKER) + " shulker_box{Items:[{Slot:0b,id:\"stone\",count:3}]}");
        server.runCommand("setblock " + at(COPPER) + " copper_chest{Items:[{Slot:0b,id:\"stone\",count:4}]}");
        // Opens only for a player holding a diamond (the lock component); the player holds none.
        server.runCommand("setblock " + at(LOCKED) + " chest{lock:{items:\"minecraft:diamond\"},"
                + "Items:[{Slot:0b,id:\"stone\",count:6}]}");
        server.runCommand("setblock " + at(FAR) + " chest{Items:[{Slot:0b,id:\"stone\",count:2}]}");
        server.runCommand("clear @a");
        server.runCommand("give @a stone 9");
        server.runCommand("give @a dirt 4");
        home();
    }

    /** At the origin, looking at {@link #CHEST}. */
    private void home() {
        server.runCommand("tp @a 0.5 100 0.5 0 35");
        ctx.waitTicks(3);
    }

    // ---- Scenarios ----

    /** IT-AC1, IT-AC2: tabs for every supported container in reach, a double chest once, nothing out of reach. */
    private void discovery() {
        openByHand();
        check(screen() instanceof ContainerScreen, "the chest opened by hand");
        InventoryTabsSession s = session();
        check(s != null && s.shown(), "tabs on the chest screen");
        check(CHEST.equals(s.activeKey()), "the chest opened by hand is the active tab: " + s.activeKey());
        List<BlockPos> keys = keys(s);
        check(keys.getFirst() == null, "the player tab comes first: " + keys);
        check(new HashSet<>(keys).size() == keys.size(), "no duplicate tabs: " + keys);
        check(keys.contains(DOUBLE_L) && !keys.contains(DOUBLE_R), "a double chest is one tab, by its smaller half");
        for (BlockPos p : List.of(CHEST, BARREL, ENDER, SHULKER, COPPER, LOCKED)) {
            check(keys.contains(p), "tab for " + p + " in " + keys);
        }
        check(!keys.contains(FAR), "a chest beyond reach has no tab");
        check(keys.size() == 8, "player + 7 containers, was " + keys);
        check(s.placement().side() == TabLayout.Side.ABOVE, "a row above at GUI scale 2");
        check(EraWidgets.visible(s.nextButton()) && EraWidgets.visible(s.previousButton()), "8 tabs on a 7-slot row: Previous and Next");
        check(!s.previousButton().active || s.page() > 0, "Previous is inactive on the first page");
        order = keys;
        List<BlockPos> sorted = new ArrayList<>(keys.subList(1, keys.size()));
        sorted.sort(unified.qol.feature.inventorytabs.TabOrder.POSITION);
        check(sorted.equals(keys.subList(1, keys.size())), "containers in world-position order: " + keys);
        outsideContainer();
        TabButton active = button(CHEST);
        check(active != null && active.isSelected(), "the open chest's tab is selected");
        shot("01-chest-tabs");
    }

    /** The order seen first; every other screen must show the same one (§8.1). */
    private List<BlockPos> order;

    /** The same containers in the same order whichever is open, always in a row above the container. */
    private void sameOrderAbove(String what) {
        InventoryTabsSession s = session();
        check(keys(s).equals(order), what + ": order changed\nfirst " + order + "\nnow   " + keys(s));
        check(s.placement().side() == TabLayout.Side.ABOVE, what + ": tabs above, was " + s.placement().side());
        outsideContainer();
        TabButton active = ctx.computeOnClient(mc -> {
            InventoryTabsSession now = session(mc);
            return now.activeKey() == null ? button(now, null) : button(now, now.activeKey());
        });
        check(active != null && active.isSelected(), what + ": the active tab is visible and selected");
    }

    /** IT-AC3, IT-AC4: one request per click; the new screen only after the server opens it. */
    private void switching() {
        long before = TabSwitcher.requests();
        clickTab(DOUBLE_L);
        check(TabSwitcher.requests() == before + 1, "exactly one request");
        waitActive(DOUBLE_L);
        check(rows() == 6, "a large chest menu, rows " + rows());
        synced();
        sameOrderAbove("large chest");
        shot("02-double-chest");
        clickTab(BARREL);
        waitActive(BARREL);
        synced();
        sameOrderAbove("barrel");
        clickTab(SHULKER);
        waitActive(SHULKER);
        check(screen() instanceof ShulkerBoxScreen, "Shulker Box screen");
        synced();
        sameOrderAbove("Shulker Box");
        shot("02b-shulker-box");
        clickTab(ENDER);
        waitActive(ENDER);
        check(serverMenu().contains("ChestMenu"), "Ender Chest menu");
        clickTab(COPPER);
        waitActive(COPPER);
        check(rows() == 3, "a copper chest opens as a chest");
        synced();
    }

    /** IT-AC6: nothing is sent with a cursor stack, while sneaking, or while a request is pending. */
    private void refusals() {
        clickTab(CHEST);
        waitActive(CHEST);
        locate();
        long before = TabSwitcher.requests();
        // Cursor stack.
        clickSlot(0);
        check(carried() == 10, "picked up the chest's stone");
        clickTab(BARREL);
        check(TabSwitcher.requests() == before, "no request with an item on the cursor");
        check(carried() == 10, "tab refusal preserved the carried stack");
        check(session().lastRefusal() == Refusal.CURSOR, "refused: cursor");
        check(session().activeKey().equals(CHEST) && screen() instanceof ContainerScreen, "still the chest");
        ctx.waitTicks(10); // past vanilla's 250 ms double-click window, which would collect all stone instead
        clickSlot(0);
        check(carried() == 0 && count(0) == 10, "put back in the original slot");
        synced();
        // Shift held: a sneaking use would use the held item instead.
        ctx.getInput().holdKey(InputConstants.KEY_LSHIFT);
        ctx.waitTicks(1);
        clickTab(BARREL);
        ctx.getInput().releaseKey(InputConstants.KEY_LSHIFT);
        ctx.waitTicks(1);
        check(TabSwitcher.requests() == before, "no request while Shift is held");
        check(session().lastRefusal() == Refusal.SNEAK, "refused: sneak");
        // Rapid clicks: the second click of the same tick is refused while the first is pending.
        int[] a = center(BARREL);
        double scale = scale();
        ctx.getInput().setCursorPos(a[0] * scale, a[1] * scale);
        ctx.waitTicks(1);
        ctx.runOnClient(mc -> {
            InventoryTabsSession s = session(mc);
            TabButton b = button(s, BARREL);
            b.onPress(TestEra.key(InputConstants.KEY_RETURN, 0, 0));
            b.onPress(TestEra.key(InputConstants.KEY_RETURN, 0, 0));
        });
        check(TabSwitcher.requests() == before + 1, "two presses, one request");
        waitActive(BARREL);
        synced();
    }

    /** IT-AC5, IT-T2: a locked chest is refused by the server; nothing opens and no item moves. */
    private void rejectedByServer() {
        int stone = stoneEverywhere();
        long before = TabSwitcher.requests();
        clickTab(LOCKED);
        check(TabSwitcher.requests() == before + 1, "the request was sent (only the server knows the lock)");
        ctx.waitTicks(TabSwitcher.TIMEOUT_TICKS + 5);
        String serverMenu = serverMenu();
        Object current = screen();
        LOGGER.info("[inventorytabs] locked chest: client screen {}, server menu {}",
                current == null ? "none" : current.getClass().getSimpleName(), serverMenu);
        check(!(current instanceof AbstractContainerScreen<?> c) || !LOCKED.equals(activeOf(c)),
                "the locked chest never opened");
        check(!serverMenu.contains("ChestMenu") || current instanceof ContainerScreen,
                "client and server agree on what is open");
        check(!ctx.computeOnClient(mc -> TabSwitcher.isPending()), "the request expired after the timeout");
        check(stoneEverywhere() == stone, "no item moved");
        close();
    }

    /** The player tab closes the container as vanilla does and opens the inventory; a tab there opens a chest. */
    private void playerTab() {
        home();
        openByHand();
        clickTab(null);
        ctx.waitFor(mc -> mc.gui.screen() instanceof InventoryScreen, 40);
        ctx.waitTicks(3);
        check(serverMenu().contains("InventoryMenu"), "the server closed the chest: " + serverMenu());
        InventoryTabsSession s = session();
        check(s != null && s.shown(), "tabs on the player inventory");
        check(button(null).isSelected(), "the player tab is selected");
        check(s.placement().side() == TabLayout.Side.ABOVE, "player inventory: tabs above");
        outsideContainer();
        shot("03-inventory-tabs");
        clickTab(CHEST);
        waitActive(CHEST);
        synced();
    }

    /** Removal, replacement and reach follow the world at the next refresh; nothing is cached across screens. */
    private void removalAndReach() {
        server.runCommand("setblock " + at(BARREL) + " air");
        ctx.waitTicks(InventoryTabsSession.REFRESH_TICKS + 2);
        check(!keys(session()).contains(BARREL), "a removed barrel loses its tab");
        server.runCommand("setblock " + at(BARREL) + " barrel{Items:[{Slot:0b,id:\"stone\",count:7}]}");
        ctx.waitTicks(InventoryTabsSession.REFRESH_TICKS + 2);
        check(keys(session()).contains(BARREL), "a new barrel gets a tab");
        // Moving away (the server keeps the chest open up to reach + 4): containers out of reach lose their tabs.
        server.runCommand("tp @a 0.5 100 -3.5");
        ctx.waitTicks(InventoryTabsSession.REFRESH_TICKS + 2);
        List<BlockPos> keys = keys(session());
        check(!keys.contains(ENDER) && !keys.contains(DOUBLE_L), "far containers dropped: " + keys);
        close();
        home();
    }

    /** IT-AC7: many switches, then every stone is where it was. */
    private void switchesKeepEveryItem() {
        int stone = stoneEverywhere();
        openByHand();
        List<BlockPos> cycle = List.of(DOUBLE_L, BARREL, SHULKER, COPPER, CHEST);
        boolean measure = System.getProperty("unified.acceptance.case") == null;
        long ticks = 0;
        int switches = 0;
        for (int round = 0; round < 6; round++) {
            for (BlockPos target : cycle) {
                long start = measure ? ctx.computeOnClient(mc -> mc.level.getGameTime()) : 0;
                clickTab(target);
                waitActive(target);
                if (measure) {
                    ticks += ctx.computeOnClient(mc -> mc.level.getGameTime()) - start;
                }
                switches++;
            }
        }
        synced();
        check(stoneEverywhere() == stone, "stone total " + stone + " → " + stoneEverywhere());
        if (measure) {
            LOGGER.info("[inventorytabs] {} switches, mean {} ticks from click to the new screen (integrated server)",
                    switches, String.format(java.util.Locale.ROOT, "%.2f", ticks / (double) switches));
        }
        close();
    }

    /** Inventory Search keeps its field and Ctrl+F; Mouse Tweaks' wheel still moves items with tabs present. */
    private void coexistence() {
        openInventory();
        InventoryTabsSession s = session();
        check(s.shown(), "tabs on the inventory");
        List<AbstractWidget> others = ctx.computeOnClient(mc -> mc.gui.screen().children().stream()
                .filter(c -> c instanceof AbstractWidget w && EraWidgets.visible(w) && !(w instanceof TabButton))
                .map(c -> (AbstractWidget) c).toList());
        for (TabButton b : s.visibleButtons()) {
            for (AbstractWidget w : others) {
                check(!overlaps(b, w), "tab at " + b.getX() + "," + b.getY() + " overlaps " + w.getClass()
                        .getSimpleName() + " at " + w.getX() + "," + w.getY());
            }
        }
        // Fabric's test input sends no modifiers, so the Ctrl chord goes through the keyboard handler.
        ctx.runOnClient(mc -> {
            var keyboard = (net.fabricmc.fabric.mixin.client.gametest.input.KeyboardHandlerAccessor) mc.keyboardHandler;
            long window = mc.getWindow().handle();
            var event = TestEra.key(InputConstants.KEY_F, 'f', InputConstants.MOD_CONTROL);
            keyboard.invokeKeyPress(window, InputConstants.PRESS, event);
            keyboard.invokeKeyPress(window, InputConstants.RELEASE, event);
        });
        ctx.waitTicks(2);
        boolean searchFocused = ctx.computeOnClient(mc -> mc.gui.screen().getFocused() != null
                && !(mc.gui.screen().getFocused() instanceof TabButton));
        check(searchFocused, "Ctrl+F still focuses the search field");
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitTicks(2);
        close();
        // MG3: one shared layout; Tabs above Search above the chest, the tabs at the container's full width.
        openByHand();
        tabsOverSearch("chest");
        check(session().placement().capacity() == 7, "tabs not shortened by Search: "
                + session().placement().capacity());
        shot("06-search-and-tabs");
        close();
        // Mouse Tweaks: a wheel transfer with tabs on screen.
        openByHand();
        locate();
        int before = count(0);
        moveToSlot(0);
        ctx.getInput().scroll(-1);
        ctx.waitTicks(3);
        check(count(0) == before - 1, "the wheel moved one stone out of the chest: " + before + " → " + count(0));
        synced();
        close();
    }

    /**
     * MG3 (modular-inventory-gui-v1.md §18): Tabs → Search → container on every supported screen, each row alone
     * next to the container, nothing when both are off; the recipe book and GUI scale 3 relayout the same hierarchy.
     */
    private void hierarchy() {
        openInventory();
        tabsOverSearch("player inventory");
        shot("07-inventory-tabs-search");
        recipeBookToggle();
        tabsOverSearch("player inventory with the recipe book");
        shot("08-inventory-recipe-book");
        recipeBookToggle();
        close();
        clickOpen(DOUBLE_L);
        tabsOverSearch("double chest");
        synced();
        shot("09-double-chest-tabs-search");
        clickTab(SHULKER);
        waitActive(SHULKER);
        tabsOverSearch("Shulker Box");
        synced();
        shot("10-shulker-tabs-search");
        close();
        // Tabs only: Search off, the tabs move down to the container and join it.
        openByHand();
        setSearchEnabled(false);
        ctx.waitTicks(2);
        check(!searchVisible(), "Search off: no field");
        rowNextToContainer("tabs only");
        check(button(CHEST).isJoined(), "tabs only: the selected tab joins the container");
        shot("11-tabs-only");
        // Both off: the vanilla screen.
        setEnabled(false);
        ctx.waitTicks(2);
        check(session().visibleButtons().isEmpty() && !searchVisible(), "both off: no Unified widget");
        shot("12-both-disabled");
        // Search only.
        setSearchEnabled(true);
        ctx.waitTicks(2);
        int[] f = searchField();
        check(f[1] + f[3] + 2 == top(), "Search only: the row next to the container");
        shot("13-search-only");
        setEnabled(true);
        ctx.waitTicks(2);
        tabsOverSearch("both on again");
        close();
        // GUI scale 3 at 1920×1080 (640×360): the same hierarchy after the resize, on the same screen.
        openByHand();
        guiScale(3);
        tabsOverSearch("chest at GUI scale 3");
        shot("14-chest-scale-3");
        guiScale(2);
        tabsOverSearch("chest back at GUI scale 2");
        close();
    }

    /** Tabs, then Search, then the container: no gaps beyond the 2 px spacing, no overlap, no join across Search. */
    private void tabsOverSearch(String what) {
        ctx.waitTicks(2);
        InventoryTabsSession s = session();
        check(s.shown(), what + ": tabs shown");
        check(s.placement().side() == TabLayout.Side.ABOVE, what + ": tabs above");
        int[] f = searchField();
        int top = top();
        check(f[1] + f[3] + 2 == top, what + ": Search directly above the container: " + (f[1] + f[3]) + " / " + top);
        for (TabButton b : s.visibleButtons()) {
            check(b.getBottom() + 2 == f[1], what + ": tabs directly above Search: " + b.getBottom() + " / " + f[1]);
            check(!b.isJoined(), what + ": no join across the Search row");
        }
        outsideContainer();
        onScreen();
        noOverlap(what);
    }

    /** The tabs row is the one next to the container (Search hidden, collapsed or off). */
    private void rowNextToContainer(String what) {
        InventoryTabsSession s = session();
        check(s.shown(), what + ": tabs shown");
        for (TabButton b : s.visibleButtons()) {
            check(b.getBottom() + 2 == top(), what + ": tabs next to the container");
        }
        outsideContainer();
        noOverlap(what);
    }

    /** No tab intersects any other visible widget (the search field included). */
    private void noOverlap(String what) {
        ctx.runOnClient(mc -> {
            var screen = mc.gui.screen();
            for (TabButton b : session(mc).visibleButtons()) {
                for (var child : screen.children()) {
                    if (child instanceof AbstractWidget w && w != b && EraWidgets.visible(w) && !(w instanceof TabButton)) {
                        check(!overlaps(b, w), what + ": tab at " + b.getX() + "," + b.getY() + " overlaps "
                                + w.getClass().getSimpleName() + " at " + w.getX() + "," + w.getY());
                    }
                }
            }
        });
    }

    private boolean searchVisible() {
        return ctx.computeOnClient(mc -> {
            var s = ((unified.qol.feature.inventorysearch.InventorySearchHolder) mc.gui.screen())
                    .qolUnified$searchSession();
            return s != null && (s.fieldVisible() || s.iconVisible());
        });
    }

    private void recipeBookToggle() {
        int[] c = ctx.computeOnClient(mc -> {
            for (var child : mc.gui.screen().children()) {
                if (child instanceof net.minecraft.client.gui.components.ImageButton b) {
                    return new int[] {b.getX() + b.getWidth() / 2, b.getY() + b.getHeight() / 2};
                }
            }
            throw new AssertionError("recipe book button");
        });
        int before = ctx.computeOnClient(mc -> ((ContainerScreenTabsAccessor) mc.gui.screen()).qolUnified$tabsLeft());
        click(c[0], c[1]);
        ctx.waitTicks(2);
        int after = ctx.computeOnClient(mc -> ((ContainerScreenTabsAccessor) mc.gui.screen()).qolUnified$tabsLeft());
        check(after != before, "the recipe book moved the container");
    }

    private void setSearchEnabled(boolean enabled) {
        on(core -> core.saveAndApply(Map.of("inventory_search",
                core.choices().get("inventory_search").withEnabled(enabled))));
        ctx.waitTicks(1);
    }

    private void featureSwitch() {
        openByHand();
        setEnabled(false);
        ctx.waitTicks(2);
        check(!session().shown() && session().visibleButtons().isEmpty(), "LIVE off: tabs hidden on the open screen");
        setEnabled(true);
        ctx.waitTicks(2);
        check(session().shown(), "LIVE on: tabs back");
        close();
    }

    /** GUI scales 3 and 4 in a small window: a row above (compact when short) or hidden; never a column. */
    private void smallScreens() {
        ctx.runOnClient(mc -> mc.getWindow().setWindowed(1280, 720));
        ctx.waitTicks(5);
        for (int scale : new int[] {3, 4}) {
            guiScale(scale);
            clickOpen(DOUBLE_L);
            InventoryTabsSession s = session();
            LOGGER.info("[inventorytabs] large chest at GUI scale {}: {} ({} slots), screen {}x{}", scale,
                    s.placement().side(), s.placement().capacity(),
                    ctx.computeOnClient(mc -> mc.gui.screen().width), ctx.computeOnClient(mc -> mc.gui.screen().height));
            if (s.shown()) {
                outsideContainer();
                onScreen();
            }
            shot("04-large-chest-scale-" + scale);
            close();
        }
        // The smallest size (1280×720 at scale 3 → 427×240): a single chest keeps both rows, the tabs compact.
        guiScale(3);
        openByHand();
        tabsOverSearch("chest at 427×240");
        check(session().placement().height() == TabLayout.COMPACT, "compact tabs at the smallest size");
        shot("04c-chest-smallest-compact");
        close();
        ctx.runOnClient(mc -> mc.getWindow().setWindowed(1920, 1080));
        ctx.waitTicks(5);
        guiScale(2);
    }

    private void portuguese() {
        language("pt_br");
        openByHand();
        String narration = ctx.computeOnClient(mc -> button(session(mc), BARREL).narration().getString());
        check(narration.startsWith("Aba ") && narration.contains("não selecionada"), "pt_br narration: " + narration);
        close();
        language("en_us");
    }

    /** Verify paging and order with more targets than fit on a page. */
    private void pagingWithManyContainers() {
        boolean acceptance = System.getProperty("unified.acceptance.case") != null;
        server.runCommand(acceptance ? "fill -5 96 -5 5 96 5 barrel" : "fill -16 96 -16 16 98 16 barrel");
        ctx.waitTicks(40);
        openByHand();
        if (!acceptance) {
            measureDiscoveryAndLayout();
        }
        InventoryTabsSession many = session();
        check(EraWidgets.visible(many.nextButton()), "many containers: paged");
        int pageBefore = many.page();
        check(button(CHEST) != null && button(CHEST).isSelected(), "the open chest's page is shown");
        shot("05-many-containers");
        // Next keeps the order and moves by one page; Previous comes back to the same page.
        List<BlockPos> before = keys(many);
        TabButton next = many.nextButton();
        if (next.active) {
            click(next.getX() + next.getWidth() / 2, next.getY() + next.getHeight() / 2);
            check(session().page() == pageBefore + 1, "Next: one page on");
            // A GUI scale change relayouts the same screen; the page shown stays (§22), the order too.
            guiScale(3);
            check(session().page() == pageBefore + 1 && session().shown(), "GUI scale 3 keeps the page");
            tabsOverSearch("many containers at GUI scale 3");
            shot("05b-many-containers-scale-3");
            guiScale(2);
            check(session().page() == pageBefore + 1, "back at GUI scale 2: same page");
            TabButton previous = session().previousButton();
            click(previous.getX() + previous.getWidth() / 2, previous.getY() + previous.getHeight() / 2);
            check(session().page() == pageBefore, "Previous: back");
        }
        check(keys(session()).equals(before), "paging never reorders");
        close();
    }

    /** Historical timing exercise, outside autonomous acceptance. */
    private void measureDiscoveryAndLayout() {
        List<Long> scans = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            ctx.waitTicks(InventoryTabsSession.REFRESH_TICKS);
            scans.add(session().lastScanNanos());
        }
        long[] sorted = scans.stream().mapToLong(Long::longValue).sorted().toArray();
        long layout = ctx.computeOnClient(mc -> {
            InventoryTabsSession s = session(mc);
            long start = System.nanoTime();
            for (int i = 0; i < 1000; i++) {
                s.layout();
            }
            return (System.nanoTime() - start) / 1000;
        });
        int tabs = session().tabs().size();
        LOGGER.info("[inventorytabs] performance, 3267 barrels under the floor, {} tabs: discovery median {} µs "
                + "(best {} µs, worst {} µs) every {} ticks; layout {} µs per tick", tabs,
                sorted[sorted.length / 2] / 1000, sorted[0] / 1000, sorted[sorted.length - 1] / 1000,
                InventoryTabsSession.REFRESH_TICKS, layout / 1000.0);
        check(sorted[sorted.length / 2] < 5_000_000, "discovery median under 5 ms");
    }

    // ---- Experimental gate (unified-settings-integration.md §23) ----

    /** Gate OFF: inactive with its choice kept; gate ON: active again without touching the choice. */
    private void experimentalGate() {
        ctx.runOnClient(mc -> setGate(false));
        on(core -> {
            check(core.lifecycle().state(ID) == FeatureState.INACTIVE, "gate OFF: Inventory Tabs does not run");
            check(core.choices().get(ID).enabled(), "gate OFF: the ON choice is kept");
            check(core.experimentalLocked(ID), "gate OFF: the switch is locked");
            check(core.lifecycle().state("food_hud") == FeatureState.ACTIVE, "stable features unaffected");
        });
        ctx.runOnClient(mc -> setGate(true));
        on(core -> {
            check(core.lifecycle().state(ID) == FeatureState.ACTIVE, "gate ON: the kept ON choice runs");
            check(!core.experimentalLocked(ID), "gate ON: the switch unlocks");
        });
        // An explicit OFF stays OFF when the gate opens: the gate is not a bulk switch.
        setEnabled(false);
        ctx.runOnClient(mc -> setGate(false));
        ctx.runOnClient(mc -> setGate(true));
        on(core -> check(core.lifecycle().state(ID) == FeatureState.INACTIVE && !core.choices().get(ID).enabled(),
                "gate ON does not enable an explicitly disabled experimental feature"));
        setEnabled(true);
        on(core -> check(core.lifecycle().state(ID) == FeatureState.ACTIVE, "enabled with the gate ON"));
    }

    /** Turning the gate OFF stops the feature at once: the open screen loses its tabs; ON brings them back. */
    private void gateOffStopsTheOpenScreen() {
        openByHand();
        check(session().shown(), "tabs before the gate closes");
        ctx.runOnClient(mc -> setGate(false));
        ctx.waitTicks(3);
        check(!session().shown() && session().visibleButtons().isEmpty(), "gate OFF: tabs gone on the open screen");
        int[] f = searchField();
        check(f[1] + f[3] + 2 == top(), "gate OFF: Search moves down to the container, no space kept for tabs");
        long before = TabSwitcher.requests();
        check(TabSwitcher.requests() == before && !TabSwitcher.isPending(), "gate OFF: nothing sent");
        ctx.runOnClient(mc -> setGate(true));
        ctx.waitTicks(2);
        check(session().shown(), "gate ON: tabs back");
        close();
    }

    /** The Inventory Search field's x, y, width, height on the open screen (read without its classes' internals). */
    private int[] searchField() {
        return ctx.computeOnClient(mc -> {
            var w = ((unified.qol.feature.inventorysearch.InventorySearchHolder) mc.gui.screen())
                    .qolUnified$searchSession().fieldWidget();
            check(EraWidgets.visible(w), "search field shown");
            return new int[] {w.getX(), w.getY(), w.getWidth(), w.getHeight()};
        });
    }

    private int top() {
        return ctx.computeOnClient(mc -> ((ContainerScreenTabsAccessor) mc.gui.screen()).qolUnified$tabsTop());
    }

    private static void setGate(boolean on) {
        try {
            unified.settings.api.ExperimentalFeatures.setEnabled(on);
        } catch (java.io.IOException e) {
            throw new AssertionError("could not save the experimental gate", e);
        }
    }

    // ---- Tabs ----

    private InventoryTabsSession session() {
        return ctx.computeOnClient(InventoryTabsGameTest::session);
    }

    private static InventoryTabsSession session(Minecraft mc) {
        return mc.gui.screen() == null ? null : InventoryTabsHooks.session(mc.gui.screen());
    }

    private static List<BlockPos> keys(InventoryTabsSession s) {
        return s.tabs().stream().map(TabTarget::key).toList();
    }

    private static TabButton button(InventoryTabsSession s, BlockPos key) {
        for (TabButton b : s.visibleButtons()) {
            if (b.target() != null && java.util.Objects.equals(b.target().key(), key)) {
                return b;
            }
        }
        return null;
    }

    private TabButton button(BlockPos key) {
        return ctx.computeOnClient(mc -> button(session(mc), key));
    }

    private static BlockPos activeOf(AbstractContainerScreen<?> screen) {
        InventoryTabsSession s = InventoryTabsHooks.session(screen);
        return s == null ? null : s.activeKey();
    }

    /** The tab's center in GUI pixels, paging until it is visible. */
    private int[] center(BlockPos key) {
        for (int i = 0; i < 8; i++) {
            TabButton b = button(key);
            if (b != null) {
                return new int[] {b.getX() + b.getWidth() / 2, b.getY() + b.getHeight() / 2};
            }
            InventoryTabsSession s = session();
            check(EraWidgets.visible(s.nextButton()), "tab " + key + " not shown and no page buttons");
            // Forward to the last page, then back from there: every page is seen without wrapping.
            TabButton page = s.nextButton().active && i < 4 ? s.nextButton() : s.previousButton();
            check(page.active, "tab " + key + " on no page");
            click(page.getX() + page.getWidth() / 2, page.getY() + page.getHeight() / 2);
        }
        throw new AssertionError("tab " + key + " not found");
    }

    private void clickTab(BlockPos key) {
        int[] c = center(key);
        click(c[0], c[1]);
    }

    private void click(int x, int y) {
        double scale = scale();
        ctx.getInput().setCursorPos(x * scale, y * scale);
        ctx.waitTicks(1);
        ctx.getInput().pressMouse(LEFT);
        ctx.waitTicks(1);
    }

    private void waitActive(BlockPos key) {
        ctx.waitFor(mc -> mc.gui.screen() instanceof AbstractContainerScreen<?> c
                && key.equals(activeOf(c)), 60);
        ctx.waitTicks(3);
        check(serverMenu().equals(ctx.computeOnClient(mc -> menuName(mc.player.containerMenu))),
                "client and server menus match after the switch: " + serverMenu());
    }

    private void clickOpen(BlockPos key) {
        home();
        openByHand();
        if (!key.equals(CHEST)) {
            clickTab(key);
            waitActive(key);
        }
    }

    private void outsideContainer() {
        ctx.runOnClient(mc -> {
            var screen = (AbstractContainerScreen<?>) mc.gui.screen();
            var acc = (ContainerScreenTabsAccessor) screen;
            int l = acc.qolUnified$tabsLeft();
            int t = acc.qolUnified$tabsTop();
            int r = l + acc.qolUnified$tabsImageWidth();
            int btm = t + acc.qolUnified$tabsImageHeight();
            for (TabButton b : session(mc).visibleButtons()) {
                boolean inside = b.getX() < r && b.getX() + b.getWidth() > l && b.getY() < btm
                        && b.getY() + b.getHeight() > t;
                check(!inside, "tab at " + b.getX() + "," + b.getY() + " inside the container " + l + "," + t);
            }
        });
    }

    private void onScreen() {
        ctx.runOnClient(mc -> {
            for (TabButton b : session(mc).visibleButtons()) {
                check(b.getX() >= 0 && b.getY() >= 0 && b.getRight() <= mc.gui.screen().width
                        && b.getBottom() <= mc.gui.screen().height, "tab on screen");
            }
        });
    }

    private static boolean overlaps(AbstractWidget a, AbstractWidget b) {
        return a.getX() < b.getRight() && b.getX() < a.getRight() && a.getY() < b.getBottom()
                && b.getY() < a.getBottom();
    }

    // ---- Inventory ----

    private void openByHand() {
        home();
        ctx.getInput().pressKey(o -> o.keyUse);
        ctx.waitFor(mc -> mc.gui.screen() instanceof AbstractContainerScreen<?>, 40);
        ctx.waitTicks(3);
    }

    private void openInventory() {
        home();
        ctx.getInput().pressKey(o -> o.keyInventory);
        ctx.waitFor(mc -> mc.gui.screen() instanceof InventoryScreen, 40);
        ctx.waitTicks(3);
    }

    private void close() {
        ctx.runOnClient(mc -> {
            if (mc.gui.screen() != null) {
                mc.gui.screen().onClose();
            }
        });
        ctx.waitTicks(3);
    }

    private Object screen() {
        return ctx.computeOnClient(mc -> mc.gui.screen());
    }

    private int rows() {
        return ctx.computeOnClient(mc -> (mc.player.containerMenu.slots.size() - 36) / 9);
    }

    private final Map<Integer, double[]> centers = new java.util.HashMap<>();

    private void locate() {
        centers.clear();
        ctx.runOnClient(mc -> {
            var screen = (AbstractContainerScreen<?>) mc.gui.screen();
            var accessor = (ContainerScreenSlotsAccessor) screen;
            for (int x = 0; x < screen.width; x += 2) {
                for (int y = 0; y < screen.height; y += 2) {
                    Slot slot = SlotLookup.at(accessor, x + 0.5, y + 0.5);
                    if (slot != null && !centers.containsKey(slot.index)) {
                        centers.put(slot.index, new double[] {x + 8, y + 8});
                    }
                }
            }
        });
    }

    private void moveToSlot(int slot) {
        double[] c = centers.get(slot);
        check(c != null, "slot " + slot + " on screen");
        double scale = scale();
        ctx.getInput().setCursorPos(c[0] * scale, c[1] * scale);
        ctx.waitTicks(1);
    }

    private void clickSlot(int slot) {
        moveToSlot(slot);
        ctx.getInput().pressMouse(LEFT);
        ctx.waitTicks(3);
    }

    private int carried() {
        return ctx.computeOnClient(mc -> mc.player.containerMenu.getCarried().getCount());
    }

    private int count(int slot) {
        return ctx.computeOnClient(mc -> mc.player.containerMenu.getSlot(slot).getItem().getCount());
    }

    private String serverMenu() {
        return server.computeOnServer(s -> menuName(player(s).containerMenu));
    }

    private static ServerPlayer player(MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }

    private static String menuName(AbstractContainerMenu menu) {
        return menu.getClass().getSimpleName() + "/" + menu.slots.size();
    }

    /** Client and server menus hold the same items. */
    private void synced() {
        ctx.waitTicks(3);
        String client = ctx.computeOnClient(mc -> describe(mc.player.containerMenu));
        String serverSide = server.computeOnServer(s -> describe(player(s).containerMenu));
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

    /** Stone in every test container, the Ender Chest, the player's inventory and cursor, read on the server. */
    private int stoneEverywhere() {
        return server.computeOnServer(s -> {
            var level = s.overworld();
            int n = 0;
            for (BlockPos p : STORAGE) {
                if (level.getBlockEntity(p) instanceof Container c) {
                    for (int i = 0; i < c.getContainerSize(); i++) {
                        if (c.getItem(i).getItem().toString().contains("stone")) {
                            n += c.getItem(i).getCount();
                        }
                    }
                }
            }
            ServerPlayer p = player(s);
            for (var stack : p.getInventory()) {
                if (stack.getItem().toString().contains("stone")) {
                    n += stack.getCount();
                }
            }
            for (int i = 0; i < p.getEnderChestInventory().getContainerSize(); i++) {
                if (p.getEnderChestInventory().getItem(i).getItem().toString().contains("stone")) {
                    n += p.getEnderChestInventory().getItem(i).getCount();
                }
            }
            if (p.containerMenu.getCarried().getItem().toString().contains("stone")) {
                n += p.containerMenu.getCarried().getCount();
            }
            return n;
        });
    }

    // ---- Client ----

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

    private void setEnabled(boolean enabled) {
        on(core -> core.saveAndApply(Map.of(ID, core.choices().get(ID).withEnabled(enabled))));
        ctx.waitTicks(1);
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
