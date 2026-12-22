package unified.viewers;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import unified.qol.QolUnifiedClient;
import unified.qol.core.gui.GuiRect;
import unified.qol.core.gui.RecipeViewers;
import unified.qol.feature.inventorysearch.InventorySearchHolder;
import unified.qol.feature.inventorytabs.InventoryTabsHooks;
import unified.qol.mixin.ContainerScreenLayoutAccessor;
import unified.test.acceptance.AcceptanceEvidence;

/**
 * RV2: what each recipe viewer's public API makes possible, shown in the real game with the packaged Unified Client
 * and the official viewer JAR. Observations that need a decision are logged ("OBSERVED"); only the claims of the
 * integration contract are assertions.
 */
public final class ViewersGameTest implements FabricClientGameTest {
    private ClientGameTestContext ctx;
    private TestSingleplayerContext world;
    private Viewer viewer;

    @Override
    public void runTest(ClientGameTestContext context) {
        ctx = context;
        AcceptanceEvidence.run(context, this::run);
    }

    private void run() {
        if (!RecipeViewers.present()) {
            AcceptanceEvidence.blocked("no recipe viewer is loaded");
        }
        for (String id : List.of("minecraft", "jei", "roughlyenoughitems", "mezz_config", "architectury", "cloth-config",
                "unified_client")) {
            FabricLoader.getInstance().getModContainer(id).ifPresent(mod -> log("loaded {} {}", id,
                    mod.getMetadata().getVersion().getFriendlyString()));
        }
        ctx.runOnClient(mc -> {
            try {
                unified.settings.api.ExperimentalFeatures.setEnabled(true); // Inventory Tabs
            } catch (java.io.IOException e) {
                throw new AssertionError(e);
            }
        });
        language("pt_br");
        try (TestSingleplayerContext opened = ctx.worldBuilder().create()) {
            world = opened;
            world.getConnection().waitForChunksRender();
            cmd("gamemode survival @a");
            cmd("difficulty peaceful");
            cmd("fill -6 99 -6 6 99 6 stone");
            cmd("fill -6 100 -6 6 104 6 air");
            cmd("setblock 0 100 2 chest[facing=north]");
            cmd("item replace block 0 100 2 container.0 with minecraft:crafting_table");
            cmd("item replace block 0 100 2 container.2 with minecraft:red_shulker_box[container=[{slot:0,item:{id:"
                    + "\"minecraft:diamond_sword\"}}]]");
            cmd("item replace block 0 100 2 container.5 with minecraft:shulker_box");
            cmd("item replace entity @a hotbar.0 with minecraft:diamond_pickaxe");
            cmd("tp @a 0.5 100 0.5 0 35");
            ctx.getInput().resizeWindow(1920, 1080);
            guiScale(2);
            check(!ViewerSearch.VIEWERS.isEmpty(), "the viewer called the prototype's plugin");
            for (Viewer v : List.copyOf(ViewerSearch.VIEWERS)) {
                viewer = v;
                viewer();
            }
        }
    }

    private void viewer() {
        openChest();
        ctx.waitFor(mc -> !viewer.items().isEmpty(), 600);
        ctx.waitTicks(20);
        log("{} indexes {} items", viewer.name(), ctx.computeOnClient(mc -> viewer.items().size()));
        sameNames();
        int starts = viewer.starts();
        liveSearch();
        check(viewer.starts() == starts, "the live switch restarted nothing: " + starts + " / " + viewer.starts());
        grammar();
        staticAlias();
        placement();
        exclusionAreas();
        keys();
        focus();
        previews();
        languageAndReload();
        close();
        ctx.runOnClient(mc -> viewer.search(""));
        setEnabled(true);
    }

    // ---- Search ----

    /** Items that share one local name cannot be told apart by the name; how many are there? */
    private void sameNames() {
        ctx.runOnClient(mc -> {
            Map<String, TreeSet<String>> ids = new HashMap<>();
            viewer.items().forEach(s -> ids.computeIfAbsent(ViewerSearch.key(s), k -> new TreeSet<>()).add(id(s)));
            ids.values().removeIf(set -> set.size() < 2);
            log("OBSERVED names shared by different items: {} {}", ids.size(), ids);
        });
    }

    private void liveSearch() {
        Map<String, String> expected = new LinkedHashMap<>();
        expected.put("elytra", "minecraft:elytra"); // English name with Portuguese selected
        expected.put("isqueiro", "minecraft:flint_and_steel"); // curated alias
        expected.put("elyrta", "minecraft:elytra"); // fuzzy
        expected.put("picareta diamond", "minecraft:diamond_pickaxe"); // one term local, one English
        setEnabled(false);
        Map<String, List<String>> off = new HashMap<>();
        for (String query : expected.keySet()) {
            off.put(query, search(query));
            check(off.get(query).contains(expected.get(query)) == viewer.findsAlone(query),
                    "'" + query + "' off: " + off.get(query));
        }
        setEnabled(true);
        expected.forEach((query, item) -> {
            List<String> on = search(query);
            log("'{}' off {} / on {}", query, off.get(query), on);
            check(on.contains(item), "'" + query + "' on finds " + item + ": " + on);
            check(on.containsAll(off.get(query)), "'" + query + "' keeps the viewer's own results");
        });
        shot("live-on");
        // The switch while the search text stays: no key press, no reload, the open screen follows.
        List<String> before = search("isqueiro");
        int refreshes = ViewerSearch.refreshes;
        setEnabled(false);
        settle();
        check(results().equals(off.get("isqueiro")), "switched off live: " + results());
        shot("live-off");
        setEnabled(true);
        settle();
        check(results().equals(before), "switched on live: " + results());
        check(ViewerSearch.refreshes == refreshes + 2 * ViewerSearch.VIEWERS.size(), "one refresh per switch");
    }

    private void grammar() {
        boolean jei = viewer.name().equals("JEI");
        String tag = jei ? "#logs" : "$logs";
        for (String query : List.of(tag, "@minecraft isqueiro", "@nomod isqueiro", "isqueiro -isqueiro", "pederneira -pederneira", "elyrta | isqueiro",
                "\"picareta diamond\"", "maca")) {
            setEnabled(false);
            List<String> off = search(query);
            setEnabled(true);
            List<String> on = search(query);
            log("OBSERVED grammar '{}': off {} {} / on {} {}", query, off.size(), head(off), on.size(), head(on));
            if (query.equals(tag)) {
                check(!off.isEmpty() && on.equals(off), "a tag query is the viewer's alone: " + off.size());
            }
        }
        // REI keeps an item when any of name, tooltip or identifier does not hold the excluded word, with or without
        // Unified (the "pederneira" control above), so only JEI is held to it.
        check(!jei || !search("isqueiro -isqueiro").contains("minecraft:flint_and_steel"),
                "exclusion also covers what Unified adds");
    }

    /** JEI only: an alias from registerIngredientAliases stays searchable while Unified Search is off. */
    private void staticAlias() {
        if (!viewer.name().equals("JEI")) {
            return;
        }
        setEnabled(false);
        List<String> off = search(JeiPrototype.STATIC_ALIAS);
        check(off.contains("minecraft:stick"), "registered alias is static: " + off);
        log("OBSERVED registered alias with Unified Search off: {}", off);
        setEnabled(true);
    }

    private void languageAndReload() {
        int starts = viewer.starts();
        close();
        language("en_us");
        openChest();
        ready();
        log("OBSERVED plugin starts across a language change: {} -> {}", starts, viewer.starts());
        check(search("elytra").contains("minecraft:elytra"), "English selected");
        check(!search("isqueiro").contains("minecraft:flint_and_steel"), "Portuguese aliases left with the language");
        close();
        language("pt_br");
        openChest();
        ready();
        check(search("isqueiro").contains("minecraft:flint_and_steel"), "back to Portuguese");
        starts = viewer.starts();
        reload();
        ready();
        log("OBSERVED plugin starts across a resource reload: {} -> {}", starts, viewer.starts());
        check(search("isqueiro").contains("minecraft:flint_and_steel"), "after a resource reload");
        starts = viewer.starts();
        cmd("reload");
        ctx.waitTicks(100);
        ready();
        log("OBSERVED plugin starts across a data reload: {} -> {}", starts, viewer.starts());
        check(search("isqueiro").contains("minecraft:flint_and_steel"), "after a data reload");
    }

    // ---- Screen space ----

    private void placement() {
        search("");
        for (int[] window : new int[][] {{1920, 1080}, {1280, 720}, {854, 480}}) {
            ctx.getInput().resizeWindow(window[0], window[1]);
            for (int scale = 1; scale <= 4; scale++) {
                if (window[0] / scale < 320 || window[1] / scale < 240) {
                    continue; // vanilla lowers such a scale itself
                }
                guiScale(scale);
                ctx.waitTicks(5);
                String where = window[0] + "x" + window[1] + " scale " + scale;
                ctx.runOnClient(mc -> {
                    GuiRect panel = viewer.panel();
                    GuiRect field = viewer.searchField();
                    Map<String, GuiRect> own = unifiedAreas(mc.gui.screen());
                    List<String> overlaps = new ArrayList<>();
                    own.forEach((name, r) -> {
                        if (panel != null && panel.intersects(r)) {
                            overlaps.add(name);
                        }
                        if (field != null && field.intersects(r)) {
                            overlaps.add(name + " and the viewer's search field");
                        }
                    });
                    log("OBSERVED placement {}: panel {} field {} unified {} overlaps {}", where, panel, field, own, overlaps);
                });
                shot("placement-" + window[0] + "-" + scale);
            }
        }
        ctx.getInput().resizeWindow(1920, 1080);
        guiScale(2);
        ctx.waitTicks(5);
    }

    private static Map<String, GuiRect> unifiedAreas(net.minecraft.client.gui.screens.Screen screen) {
        Map<String, GuiRect> own = new LinkedHashMap<>();
        var search = ((InventorySearchHolder) screen).qolUnified$searchSession();
        if (search != null && search.fieldVisible()) {
            var w = search.fieldWidget();
            own.put("search", new GuiRect(w.getX(), w.getY(), w.getWidth(), w.getHeight()));
        }
        var tabs = InventoryTabsHooks.session(screen);
        if (tabs != null && tabs.shown()) {
            tabs.visibleButtons().forEach(b -> own.put("tab " + b.slot(),
                    new GuiRect(b.getX(), b.getY(), b.getWidth(), b.getHeight())));
        }
        return own;
    }

    /** An area on the item panel's side: the viewer must be asked for it and move its items away. */
    private void exclusionAreas() {
        search("");
        GuiRect before = ctx.computeOnClient(mc -> viewer.panel());
        shot("exclusion-before");
        int queries = viewer.exclusionQueries();
        ctx.runOnClient(mc -> ViewerSearch.exclusions = List.of(new GuiRect(before.x() + before.width() / 2,
                before.y(), before.width() / 2, before.height() / 2)));
        ctx.waitTicks(20);
        GuiRect after = ctx.computeOnClient(mc -> viewer.panel());
        check(viewer.exclusionQueries() > queries, "the viewer asked for exclusion areas");
        log("OBSERVED exclusion areas: {} queries, panel {} -> {}", viewer.exclusionQueries() - queries, before, after);
        shot("exclusion-after");
        ViewerSearch.exclusions = List.of();
        ctx.waitTicks(20);
    }

    // ---- Input ----

    private void keys() {
        search("");
        // Typing in Inventory Search must not reach the viewer's shortcuts (R, U, A) or Unified's own keys.
        ctx.runOnClient(mc -> {
            var session = ((InventorySearchHolder) mc.gui.screen()).qolUnified$searchSession();
            check(session != null && session.fieldVisible(), "Inventory Search is shown beside " + viewer.name());
        });
        int[] field = ctx.computeOnClient(mc -> {
            var w = ((InventorySearchHolder) mc.gui.screen()).qolUnified$searchSession().fieldWidget();
            return new int[] {w.getX() + w.getWidth() / 2, w.getY() + w.getHeight() / 2};
        });
        click(field);
        type("rua");
        String typed = ctx.computeOnClient(mc -> mc.gui.screen() instanceof ContainerScreen s
                ? ((InventorySearchHolder) s).qolUnified$searchSession().text() : String.valueOf(mc.gui.screen()));
        check(typed.equals("rua"), "r, u and a are typed into Inventory Search: " + typed);
        ctx.runOnClient(mc -> check(!viewer.searchFocused() && !viewer.recipesOpen(), "the viewer stays out of it"));
        shot("typing");
        for (int i = 0; i < 3; i++) {
            ctx.getInput().pressKey(InputConstants.KEY_BACKSPACE);
        }
        close();
        openChest();
        // Ctrl+F belongs to the viewer.
        ctx.getInput().holdControl();
        ctx.getInput().pressKey(InputConstants.KEY_F);
        ctx.getInput().releaseControl();
        ctx.waitTicks(3);
        ctx.runOnClient(mc -> log("OBSERVED Ctrl+F: viewer focused {}, Inventory Search focused {}",
                viewer.searchFocused(), ((InventorySearchHolder) mc.gui.screen()).qolUnified$searchSession().focused()));
        ctx.runOnClient(mc -> check(!((InventorySearchHolder) mc.gui.screen()).qolUnified$searchSession().focused(),
                "Unified leaves Ctrl+F to the viewer"));
        boolean focused = ctx.computeOnClient(mc -> viewer.searchFocused());
        if (focused) {
            type("u"); // U opens Unified Settings elsewhere
            check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof ContainerScreen),
                    "typing u in the viewer's search opens nothing");
        }
        close();
        openChest();
        ctx.runOnClient(mc -> viewer.search(""));
    }

    /** Recipes and uses, by API and with the viewer's keys over a slot; leaving returns to the container. */
    private void focus() {
        for (boolean uses : new boolean[] {false, true}) {
            ctx.runOnClient(mc -> {
                if (uses) {
                    viewer.showUses(new ItemStack(Items.STICK));
                } else {
                    viewer.showRecipes(new ItemStack(Items.CRAFTING_TABLE));
                }
            });
            ctx.waitTicks(5);
            check(ctx.computeOnClient(mc -> viewer.recipesOpen()), "API opens " + (uses ? "uses" : "recipes"));
            shot(uses ? "uses" : "recipes");
            ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
            ctx.waitTicks(5);
            check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof ContainerScreen), "Escape returns to the chest");
        }
        hover(slot(0));
        ctx.getInput().pressKey(InputConstants.KEY_R);
        ctx.waitTicks(5);
        String opened = ctx.computeOnClient(mc -> mc.gui.screen().getClass().getName());
        boolean byKey = ctx.computeOnClient(mc -> viewer.recipesOpen());
        log("OBSERVED R over a slot opens recipes: {} ({})", byKey, opened);
        shot("r-key");
        for (int i = 0; i < 3 && !ctx.computeOnClient(mc -> mc.gui.screen() instanceof ContainerScreen); i++) {
            ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
            ctx.waitTicks(5);
        }
    }

    /** Unified's tooltips over a container slot and over the viewer's own list. */
    private void previews() {
        hover(slot(2));
        ctx.waitTicks(5);
        shot("shulker-preview-slot");
        hover(slot(54)); // first hotbar slot of a 27-slot chest is 27 + 27
        ctx.waitTicks(5);
        shot("item-tooltip-slot");
        search("shulker");
        GuiRect panel = ctx.computeOnClient(mc -> viewer.panel());
        hover(new int[] {panel.x() + 12, 38}); // the first listed item in both viewers at this size
        ctx.waitTicks(5);
        shot("viewer-list-tooltip");
        // A tab click still selects the box with the viewer's panel open.
        var tabs = ctx.computeOnClient(mc -> InventoryTabsHooks.session(mc.gui.screen()));
        if (tabs != null && ctx.computeOnClient(mc -> tabs.shown())) {
            int[] tab = ctx.computeOnClient(mc -> tabs.visibleButtons().stream().filter(b -> b.slot() == 2)
                    .map(b -> new int[] {b.getX() + b.getWidth() / 2, b.getY() + b.getHeight() / 2}).findFirst()
                    .orElseThrow());
            click(tab);
            ctx.waitTicks(5);
            shot("tab-selected");
            check(ctx.computeOnClient(mc -> unified.qol.core.gui.ContainerViews.active(
                    (AbstractContainerScreen<?>) mc.gui.screen()) != null), "the tab shows its box");
        } else {
            log("OBSERVED Inventory Tabs are not shown in this layout");
        }
    }

    // ---- Helpers ----

    private List<String> search(String text) {
        ctx.runOnClient(mc -> viewer.search(text));
        settle();
        return results();
    }

    private List<String> results() {
        return ctx.computeOnClient(mc -> viewer.results().stream().map(ViewersGameTest::id).distinct().sorted().toList());
    }

    private void settle() {
        ctx.waitTicks(15); // REI searches on its own threads
    }

    private void ready() {
        ctx.waitFor(mc -> !viewer.items().isEmpty(), 1200);
        ctx.waitTicks(20);
    }

    private static String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private static List<String> head(List<String> list) {
        return list.subList(0, Math.min(6, list.size()));
    }

    private void openChest() {
        ctx.getInput().pressKey(o -> o.keyUse);
        ctx.waitFor(mc -> mc.gui.screen() instanceof ContainerScreen, 100);
        ctx.waitTicks(10);
    }

    private void close() {
        ctx.runOnClient(mc -> {
            if (mc.gui.screen() != null) {
                mc.gui.screen().onClose();
            }
        });
        ctx.waitTicks(5);
    }

    private void type(String text) {
        for (char c : text.toCharArray()) {
            ctx.getInput().pressKey(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_A + (c - 'a')));
            ctx.getInput().typeChar(c); // a real keystroke is the key and its character
            ctx.waitTick();
        }
    }

    private int[] slot(int menuSlot) {
        return ctx.computeOnClient(mc -> {
            var screen = (AbstractContainerScreen<?>) mc.gui.screen();
            var layout = (ContainerScreenLayoutAccessor) screen;
            Slot s = screen.getMenu().getSlot(menuSlot);
            return new int[] {layout.qolUnified$layoutLeft() + s.x + 8, layout.qolUnified$layoutTop() + s.y + 8};
        });
    }

    private void hover(int[] at) {
        double scale = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos(at[0] * scale, at[1] * scale);
        ctx.waitTicks(2);
    }

    private void click(int[] at) {
        hover(at);
        ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTicks(2);
    }

    private void setEnabled(boolean enabled) {
        ctx.runOnClient(mc -> {
            var core = QolUnifiedClient.core();
            core.saveAndApply(Map.of("unified_search", core.choices().get("unified_search").withEnabled(enabled)));
        });
        ctx.waitTicks(3);
    }

    private void language(String code) {
        ctx.runOnClient(mc -> {
            mc.options.languageCode = code;
            mc.getLanguageManager().setSelected(code);
        });
        reload();
    }

    private void reload() {
        CompletableFuture<Void> reload = ctx.computeOnClient(mc -> mc.reloadResourcePacks());
        ctx.waitFor(mc -> reload.isDone() && mc.gui.overlay() == null, 1200);
        ctx.waitTicks(5);
    }

    private void guiScale(int scale) {
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(scale);
            mc.resizeGui();
        });
        ctx.waitTicks(3);
    }

    private void cmd(String command) {
        world.getServer().runCommand(command);
    }

    private void shot(String name) {
        ctx.takeScreenshot("viewers-" + viewer.name().toLowerCase(java.util.Locale.ROOT) + "-" + name);
    }

    private static void log(String message, Object... args) {
        ViewerSearch.LOGGER.info("[viewers] " + message, args);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
