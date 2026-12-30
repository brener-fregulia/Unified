package unified.viewers;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import unified.client.era.ClientEra;
import unified.qol.QolUnifiedClient;
import unified.qol.core.gui.ContainerViews;
import unified.qol.core.gui.GuiRect;
import unified.qol.core.gui.RecipeViewers;
import unified.qol.feature.inventorysearch.InventorySearchHolder;
import unified.qol.feature.inventorytabs.InventoryTabsHooks;
import unified.qol.feature.inventorytabs.TabButton;
import unified.qol.feature.inventorytabs.TabLayout;
import unified.qol.feature.unifiedsearch.ViewerSearch;
import unified.qol.mixin.ContainerScreenLayoutAccessor;
import unified.qol.ui.FeatureNotices;
import unified.settings.ui.UnifiedSettingsScreen;
import unified.test.acceptance.AcceptanceEvidence;
import unified.test.era.TestEra;

/**
 * RV3 acceptance (unified-search-v1.md §17): the packaged Unified Client with JEI, REI, both or neither, in the real
 * game with real input. The viewers are the official JARs; the probes read them through their public API.
 */
public final class ViewersGameTest implements FabricClientGameTest {
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("unified_recipe_viewers_test");
    /** The corpus with Portuguese selected: query and the item it must find while Unified Search is on. */
    private static final Map<String, String> CORPUS = new LinkedHashMap<>();

    static {
        CORPUS.put("elytra", "minecraft:elytra"); // English name
        CORPUS.put("isqueiro", "minecraft:flint_and_steel"); // historical name
        CORPUS.put("elyrta", "minecraft:elytra"); // typo
        CORPUS.put("picareta diamond", "minecraft:diamond_pickaxe"); // one term Portuguese, one English
    }

    private ClientGameTestContext ctx;
    private TestSingleplayerContext world;
    /** The viewer under test; null in the case without any. */
    private Viewer viewer;

    @Override
    public void runTest(ClientGameTestContext context) {
        ctx = AcceptanceEvidence.nested(context);
        AcceptanceEvidence.run(context, this::run);
    }

    private void run() {
        String id = System.getProperty("unified.acceptance.case", "");
        for (String mod : List.of("minecraft", "jei", "roughlyenoughitems", "mezz_config", "architectury", "emi",
                "cloth-config", "sodium", "unified_client")) {
            FabricLoader.getInstance().getModContainer(mod).ifPresent(m -> log("loaded {} {}", mod,
                    m.getMetadata().getVersion().getFriendlyString()));
        }
        check(RecipeViewers.present() != id.startsWith("RV3-NONE"), "the case's viewers are the installed ones: "
                + RecipeViewers.installed());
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
            TestEra.waitForChunks(world);
            build();
            window(1920, 1080, 2);
            try {
                scenario();
            } catch (RuntimeException | AssertionError failure) {
                shot("failure"); // the evidence class takes its own only after the world closed
                throw failure;
            }
        }
    }

    private void scenario() {
        if (RecipeViewers.installed().isEmpty()) {
            none();
            return;
        }
        if (Boolean.getBoolean("unified.viewers.replaceStorage")) {
            replaced();
            return;
        }
        openAt("chest");
        for (Viewer v : List.copyOf(Viewer.ALL)) {
            ctx.waitFor(mc -> v.ready(), 1200);
        }
        check(Viewer.ALL.size() == RecipeViewers.installed().size(), "every viewer called its probe: "
                + Viewer.ALL.stream().map(Viewer::name).toList() + " for " + RecipeViewers.installed());
        // REI on NeoForge would create an annotated plugin twice; Unified gives it one object.
        long searches = Viewer.ALL.stream().filter(v -> !v.modId().equals(RecipeViewers.EMI)).count();
        check(ViewerSearch.attached() == searches, "one search for each viewer: " + ViewerSearch.attached());
        close();
        for (Viewer v : List.copyOf(Viewer.ALL)) {
            viewer = v;
            viewer();
        }
    }

    // ---- The world: one stand per container, each looked at from in front ----

    private static final List<String> STANDS = List.of("chest", "double", "barrel", "ender", "shulker");

    private void build() {
        cmd("gamemode survival @a");
        cmd("difficulty peaceful");
        cmd("fill -6 99 -6 40 99 6 stone");
        cmd("fill -6 100 -6 40 104 6 air");
        cmd("setblock 0 100 2 chest[facing=north]");
        cmd("setblock 8 100 2 chest[facing=north,type=left]");
        cmd("setblock 9 100 2 chest[facing=north,type=right]");
        cmd("setblock 16 100 2 barrel[facing=up]");
        cmd("setblock 24 100 2 ender_chest[facing=north]");
        cmd("setblock 32 100 2 shulker_box[facing=up]");
        String sword = "minecraft:red_shulker_box[container=[{slot:0,item:{id:\"minecraft:diamond_sword\"}}]]";
        for (String target : List.of("block 0 100 2", "block 16 100 2")) {
            cmd("item replace " + target + " container.0 with minecraft:crafting_table");
            cmd("item replace " + target + " container.2 with " + sword);
            cmd("item replace " + target + " container.5 with minecraft:shulker_box");
            cmd("item replace " + target + " container.9 with minecraft:stone 32");
        }
        for (int i = 0; i < 27; i++) { // both halves: more boxes than any row or column holds
            cmd("item replace block 8 100 2 container." + i + " with minecraft:blue_shulker_box");
        }
        cmd("item replace entity @a enderchest.0 with minecraft:crafting_table");
        cmd("item replace entity @a enderchest.2 with " + sword);
        cmd("item replace entity @a enderchest.5 with minecraft:shulker_box");
        cmd("item replace block 32 100 2 container.0 with minecraft:crafting_table");
        cmd("item replace entity @a hotbar.0 with minecraft:diamond_pickaxe");
        cmd("item replace entity @a weapon.offhand with minecraft:totem_of_undying");
    }

    // ---- Without any viewer ----

    private void none() {
        check(notices().isEmpty(), "Unified Settings names no viewer: " + notices());
        for (String type : List.of("mezz.jei.api.IModPlugin", "me.shedaniel.rei.api.client.plugins.REIClientPlugin",
                "dev.emi.emi.api.EmiPlugin")) {
            try {
                Class.forName(type);
                throw new AssertionError(type + " is on the class path");
            } catch (ClassNotFoundException expected) {
                // the adapters that name it were never loaded either: loading one would fail
            }
        }
        openAt("chest");
        hover(slot(0));
        ctrlF();
        check(inventorySearchFocused(), "Ctrl+F focuses Inventory Search");
        offhandKept();
        close();
        sideColumn();
        settingsShot();
    }

    // ---- Another mod replaced JEI's storage after Unified ----

    private void replaced() {
        viewer = Viewer.ALL.getFirst();
        openAt("chest");
        ctx.waitFor(mc -> viewer.ready(), 1200);
        ctx.waitTicks(20);
        RecipeViewers.SearchUse use = ctx.computeOnClient(mc -> RecipeViewers.attached("jei").searchUse());
        check(use == RecipeViewers.SearchUse.UNAVAILABLE, "the lost storage is noticed: " + use);
        check(notices().size() == 1, "and Unified Settings says so: " + notices());
        check(!search("isqueiro").contains("minecraft:flint_and_steel"), "JEI's search is its own");
        check(search("pederneira").contains("minecraft:flint_and_steel"), "and works");
        check(!search("#logs").isEmpty(), "with its tags");
        settingsShot();
    }

    // ---- One viewer ----

    private void viewer() {
        openAt("chest");
        ctx.waitFor(mc -> viewer.ready(), 1200);
        ctx.waitTicks(20);
        Map<String, List<String>> alone = nativeResults();
        chooseInputMethod(alone);
        int starts = viewer.starts();
        if (nativeOnly()) {
            searchStaysNative(alone);
        } else {
            liveSearch(alone);
            grammar(alone);
        }
        check(viewer.starts() == starts, "the live switch restarted nothing: " + starts + " / " + viewer.starts());
        placement();
        keys();
        recipes();
        previews();
        close();
        screens();
        sideColumn();
        settings();
        languageAndReload();
        close();
        openAt("chest");
        ctx.runOnClient(mc -> viewer.search(""));
        close();
    }

    private boolean jei() {
        return viewer.name().equals("JEI");
    }

    /** EMI's public API does not let Unified Search take part in its search (unified-search-v1.md §18). */
    private boolean emi() {
        return viewer.name().equals("EMI");
    }

    /** REI on NeoForge 26.2 to 26.4: choosing Unified would end the game, so Unified is not offered there (Q-REI). */
    private boolean reiFault() {
        return viewer.name().equals("REI") && System.getProperty("unified.acceptance.case", "").startsWith("RV4-REI")
                && Set.of("26.2.820", "26.3.825", "26.4.827").contains(FabricLoader.getInstance()
                        .getModContainer(RecipeViewers.REI).orElseThrow().getMetadata().getVersion().getFriendlyString()
                        .split("\\+", 2)[0]);
    }

    private boolean nativeOnly() {
        return emi() || reiFault();
    }

    /** A word that finds the flint and steel in this viewer while Unified Search is on: its alias, or its own name. */
    private String word() {
        return nativeOnly() ? "pederneira" : "isqueiro";
    }

    // ---- Search ----

    private List<String> grammarQueries() {
        String tag = jei() || emi() ? "#logs" : "$logs";
        return List.of("", "pederneira", "diamante", tag, "@minecraft isqueiro", "@nomod isqueiro", "isqueiro -isqueiro",
                "pederneira -pederneira", "elyrta | isqueiro", "\"picareta diamond\"", "maca", "minecraft:elytra");
    }

    /** What the viewer finds without Unified: JEI with the switch off, REI with its own default input method. */
    private Map<String, List<String>> nativeResults() {
        setEnabled(!jei());
        Map<String, List<String>> alone = new LinkedHashMap<>();
        for (String query : CORPUS.keySet()) {
            alone.put(query, search(query));
            check(alone.get(query).contains(CORPUS.get(query)) == viewer.findsAlone(query),
                    "'" + query + "' alone: " + alone.get(query));
        }
        for (String query : grammarQueries()) {
            alone.put(query, search(query));
        }
        setEnabled(true);
        return alone;
    }

    /** REI offers Unified among its input methods; the player chooses it in REI's own menu, as the settings explain. */
    private void chooseInputMethod(Map<String, List<String>> alone) {
        List<String> before = notices();
        if (jei()) {
            check(before.stream().anyMatch(n -> n.contains("mesmos nomes")), "JEI needs no choice: " + before);
            return;
        }
        if (emi()) {
            check(before.size() == 1 && before.getFirst().contains("não permite"), "the settings say what EMI lacks: " + before);
            settingsShot();
            openAt("chest");
            return;
        }
        if (reiFault()) {
            check(before.size() == 1 && before.getFirst().contains("fecha o jogo"), "the settings say why it is off: " + before);
            check(before.stream().noneMatch(n -> n.contains("Meios de Entrada")), "and lead to no menu: " + before);
            settingsShot();
            openAt("chest");
            return;
        }
        check(before.stream().anyMatch(n -> n.contains("Meios de Entrada")), "the settings explain the choice: " + before);
        settingsShot();
        openAt("chest");
        search("isqueiro");
        shot("rei-hint");
        GuiRect field = ctx.computeOnClient(mc -> viewer.otherAreas().getFirst());
        int[] filter = {field.right() + 13, field.y() + field.height() / 2};
        hover(filter);
        shot("rei-filter-button");
        ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        ctx.waitTicks(10);
        shot("rei-filter-menu");
        hover(new int[] {field.right() + 60, field.y() - 20}); // "Meios de Entrada...", the second of three rows
        ctx.waitTicks(20);
        shot("rei-input-methods");
        // REI 26.3.825 draws no text in any of its submenus; Unified is the first of the two rows.
        click(new int[] {field.right() + 200, field.y() - 32});
        ctx.waitTicks(10);
        shot("rei-method-chosen");
        List<String> after = notices();
        check(after.stream().anyMatch(n -> n.contains("mesmos nomes")), "REI uses Unified now: " + after);
        ready();
        settle();
        check(results().contains("minecraft:flint_and_steel"), "the search already typed follows the choice: " + results());
    }

    /** EMI, and REI where its menu is faulty, answers every query, its grammar included, exactly as it does alone, whatever the Unified Search switch says. */
    private void searchStaysNative(Map<String, List<String>> alone) {
        for (boolean on : new boolean[] {false, true}) {
            setEnabled(on);
            alone.forEach((query, own) -> {
                List<String> found = search(query);
                log("native '{}' {}: {} {}", query, on, found.size(), head(found));
                check(found.equals(own), "'" + query + "' with the switch " + on + " is the viewer's own result: " + head(own)
                        + " / " + head(found));
            });
        }
        check(alone.get("pederneira").contains("minecraft:flint_and_steel"), "the viewer finds the Portuguese name");
        check(!alone.get(emi() ? "#logs" : "$logs").isEmpty(), "and its tags");
        shot("native-search");
    }

    private void liveSearch(Map<String, List<String>> alone) {
        setEnabled(false);
        for (String query : alone.keySet()) {
            List<String> off = search(query);
            check(off.equals(alone.get(query)), "'" + query + "' off is the viewer's own result, in its order: "
                    + head(alone.get(query)) + " / " + head(off));
        }
        setEnabled(true);
        CORPUS.forEach((query, item) -> {
            List<String> on = search(query);
            log("'{}' alone {} / on {}", query, alone.get(query), on);
            check(on.contains(item), "'" + query + "' on finds " + item + ": " + on);
            keepsOwn(query, alone.get(query), on);
        });
        shot("live-on");
        // The switch while the search text stays: no key press, no reload, the open screen follows.
        List<String> before = search("isqueiro");
        setEnabled(false);
        settle();
        check(results().equals(alone.get("isqueiro")), "switched off live: " + results());
        check(ctx.computeOnClient(mc -> viewer.searchText()).equals("isqueiro"), "the text stays");
        shot("live-off");
        setEnabled(true);
        settle();
        check(results().equals(before), "switched on live: " + results());
    }

    /** The viewer's own results are all still there, in their own order. */
    private void keepsOwn(String query, List<String> alone, List<String> on) {
        check(on.stream().filter(alone::contains).toList().equals(alone), "'" + query + "' keeps the viewer's own results "
                + "and order: " + head(alone) + " / " + head(on));
    }

    private void grammar(Map<String, List<String>> alone) {
        for (String query : grammarQueries()) {
            List<String> on = search(query);
            if (query.equals("isqueiro -isqueiro")) {
                continue; // the viewer lists everything for an unknown word excluded from itself; see below
            }
            log("grammar '{}': alone {} {} / on {} {}", query, alone.get(query).size(), head(alone.get(query)), on.size(),
                    head(on));
            keepsOwn(query, alone.get(query), on);
        }
        for (String strict : List.of("", jei() ? "#logs" : "$logs", "\"picareta diamond\"", "minecraft:elytra",
                "@nomod isqueiro")) {
            check(search(strict).equals(alone.get(strict)), "'" + strict + "' is the viewer's alone");
        }
        check(search("@minecraft isqueiro").contains("minecraft:flint_and_steel"), "combined with a mod filter");
        check(search("elyrta | isqueiro").containsAll(List.of("minecraft:elytra", "minecraft:flint_and_steel")),
                "both sides of an or");
        // REI keeps an item when any of name, tooltip or identifier lacks the excluded word, with or without Unified
        // ("pederneira -pederneira" is its own control), so only JEI is held to it.
        check(!jei() || !search("isqueiro -isqueiro").contains("minecraft:flint_and_steel"),
                "exclusion also covers what Unified adds");
    }

    private void languageAndReload() {
        openAt("chest");
        search(word());
        close();
        language("en_us");
        openAt("chest");
        ready();
        if (reiFault()) {
            search(""); // alone, REI keeps the results of a typed word until the text changes
            search(word());
        }
        List<String> left = results();
        String text = ctx.computeOnClient(mc -> viewer.searchText());
        ctx.waitTicks(40);
        List<String> later = results();
        check(!left.contains("minecraft:flint_and_steel"), "Portuguese aliases left with the language: '" + text + "' lists "
                + left.size() + " " + head(left) + ", two seconds later " + later.size() + " " + head(later));
        check(search("elytra").contains("minecraft:elytra"), "English selected");
        close();
        settingsShot();
        language("pt_br");
        openAt("chest");
        ready();
        check(search(word()).contains("minecraft:flint_and_steel"), "back to Portuguese");
        reload();
        ready();
        check(results().contains("minecraft:flint_and_steel"), "the open search survives a resource reload: " + results());
        cmd("reload");
        ctx.waitTicks(100);
        ready();
        check(results().contains("minecraft:flint_and_steel"), "and a data reload: " + results());
    }

    // ---- Screen space ----

    private void placement() {
        search("");
        for (int[] size : new int[][] {{1920, 1080}, {1280, 720}, {854, 480}}) {
            for (int scale = 1; scale <= 4; scale++) {
                if (size[0] / scale < 320 || size[1] / scale < 240) {
                    continue; // vanilla lowers such a scale itself
                }
                window(size[0], size[1], scale);
                clear(size[0] + "x" + size[1] + " scale " + scale);
                shot("placement-" + size[0] + "-" + scale);
            }
        }
        window(1920, 1080, 2);
    }

    /** Nothing of Unified's lies under the viewer's item panel or search field, or the reverse. */
    private void clear(String where) {
        ctx.runOnClient(mc -> {
            GuiRect panel = viewer.panel();
            Map<String, GuiRect> own = unifiedAreas(ClientEra.screen(mc));
            List<String> overlaps = new ArrayList<>();
            own.forEach((name, r) -> {
                if (viewer.covers(r)) {
                    overlaps.add(name + " and the panel");
                }
                if (!jei() && viewer.otherAreas().getFirst().intersects(r)) {
                    overlaps.add(name + " and the viewer's search field");
                }
            });
            log("placement {}: panel {} other {} unified {}", where, panel, viewer.otherAreas(), own);
            check(overlaps.isEmpty(), where + ": " + overlaps);
        });
    }

    private static Map<String, GuiRect> unifiedAreas(Screen screen) {
        Map<String, GuiRect> own = new LinkedHashMap<>();
        var search = ((InventorySearchHolder) screen).qolUnified$searchSession();
        if (search != null && search.fieldVisible()) {
            own.put("search", rect(search.fieldWidget()));
        }
        var tabs = InventoryTabsHooks.session(screen);
        if (tabs != null && tabs.shown()) {
            own.put("parent tab", rect(tabs.parentButton()));
            tabs.visibleButtons().forEach(b -> own.put("tab " + b.slot(), rect(b)));
        }
        return own;
    }

    private static GuiRect rect(net.minecraft.client.gui.components.AbstractWidget w) {
        return new GuiRect(w.getX(), w.getY(), w.getWidth(), w.getHeight());
    }

    /**
     * A double chest at GUI scale 3 in 1280 × 720 has no row above it: the tabs stand in a column on its left, where the
     * viewers keep their bookmarks. Paging, selecting and returning work there.
     */
    private void sideColumn() {
        String name = viewer == null ? "none" : viewer.name();
        if (viewer != null) { // three bookmarks (A over a listed item), so the left side is in use
            openAt("double");
            search("diamante");
            GuiRect panel = ctx.computeOnClient(mc -> viewer.panel());
            for (int i = 0; i < 3; i++) {
                hover(new int[] {panel.x() + 12 + 18 * i, 38});
                ctx.getInput().pressKey(InputConstants.KEY_A);
                ctx.waitTicks(3);
            }
            search("");
            shot("bookmarks");
            close();
        }
        window(1280, 720, 3);
        openAt("double");
        ctx.waitTicks(10);
        shot("side-column");
        if (RecipeViewers.installed().contains(RecipeViewers.REI)) {
            // REI takes clicks in that margin with an invisible widget: no column with it (inventory-tabs-v1.md).
            check(!tabsShown(), "no tabs where REI would take their clicks");
            close();
            window(1920, 1080, 2);
            return;
        }
        ctx.runOnClient(mc -> {
            var tabs = InventoryTabsHooks.session(ClientEra.screen(mc));
            check(tabs.shown() && tabs.placement().side() == TabLayout.Side.LEFT, name + ": the tabs use the left column: "
                    + tabs.placement());
            check(tabs.nextButton().active, "more boxes than the column holds");
        });
        if (viewer != null) {
            clear("side column");
        }
        int page = ctx.computeOnClient(mc -> InventoryTabsHooks.session(ClientEra.screen(mc)).page());
        click(centre(mc -> InventoryTabsHooks.session(ClientEra.screen(mc)).nextButton()));
        check(ctx.computeOnClient(mc -> InventoryTabsHooks.session(ClientEra.screen(mc)).page()) == page + 1, "next page");
        click(centre(mc -> InventoryTabsHooks.session(ClientEra.screen(mc)).visibleButtons().getFirst()));
        ctx.waitTicks(5);
        check(viewShown(), "a tab in the column shows its box");
        shot("side-column-box");
        click(centre(mc -> InventoryTabsHooks.session(ClientEra.screen(mc)).parentButton()));
        ctx.waitTicks(5);
        check(!viewShown(), "and the first tab returns");
        close();
        window(1920, 1080, 2);
    }

    // ---- Every inventory screen ----

    private void screens() {
        for (String stand : STANDS) {
            openAt(stand);
            ctx.waitTicks(5);
            clear(stand);
            check(search(word()).contains("minecraft:flint_and_steel"), stand + ": the viewer's search works");
            search("");
            boolean box = stand.equals("shulker");
            check(tabsShown() != box, stand + ": tabs " + tabsShown());
            shot("screen-" + stand);
            if (!box) {
                click(centre(mc -> InventoryTabsHooks.session(ClientEra.screen(mc)).visibleButtons().getFirst()));
                ctx.waitTicks(5);
                check(viewShown(), stand + ": the compact box view opens");
                clear(stand + " box view");
                shot("screen-" + stand + "-box");
            }
            ctrlF();
            check(ctx.computeOnClient(mc -> answersCtrlF().searchFocused()), stand + ": Ctrl+F");
            close();
        }
        openInventory(InventoryScreen.class);
        clear("survival inventory");
        check(search(word()).contains("minecraft:flint_and_steel"), "survival inventory: search");
        search("");
        shot("screen-inventory");
        ctrlF();
        check(ctx.computeOnClient(mc -> answersCtrlF().searchFocused()), "survival inventory: Ctrl+F");
        close();
        cmd("gamemode creative @a");
        ctx.waitTicks(10);
        openInventory(CreativeModeInventoryScreen.class);
        check(search(word()).contains("minecraft:flint_and_steel"), "creative inventory: search");
        search("");
        shot("screen-creative");
        close();
        cmd("gamemode survival @a");
        ctx.waitTicks(10);
    }

    private void openInventory(Class<? extends Screen> type) {
        ctx.getInput().pressKey(o -> o.keyInventory);
        ctx.waitFor(mc -> type.isInstance(ClientEra.screen(mc)), 100);
        ctx.waitTicks(10);
    }

    // ---- Input ----

    private void keys() {
        search("");
        // Typing in Inventory Search must not reach the viewer's shortcuts (R, U, A) or Unified's own keys.
        click(centre(mc -> ((InventorySearchHolder) ClientEra.screen(mc)).qolUnified$searchSession().fieldWidget()));
        type("rua");
        String typed = ctx.computeOnClient(mc -> ClientEra.screen(mc) instanceof ContainerScreen s
                ? ((InventorySearchHolder) s).qolUnified$searchSession().text() : String.valueOf(ClientEra.screen(mc)));
        check(typed.equals("rua"), "r, u and a are typed into Inventory Search: " + typed);
        ctx.runOnClient(mc -> check(!viewer.searchFocused() && !viewer.recipesOpen(), "the viewer stays out of it"));
        close();
        // Ctrl+F over an item: the viewer's search gets the keyboard and nothing is swapped into the offhand.
        openAt("chest");
        hover(slot(0));
        ctrlF();
        Viewer answers = answersCtrlF();
        check(ctx.computeOnClient(mc -> answers.searchFocused()), "Ctrl+F focuses " + answers.name() + "'s search");
        check(!inventorySearchFocused(), "not Inventory Search");
        offhandKept();
        type("uma"); // U opens Unified Settings elsewhere, A bookmarks
        settle();
        String text = ctx.computeOnClient(mc -> answers.searchText());
        check(text.equals("uma"), "typed into the viewer: " + text);
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc) instanceof ContainerScreen), "nothing else opened");
        shot("ctrl-f");
        ctx.runOnClient(mc -> answers.search(""));
        close();
        openAt("chest");
        if (Viewer.ALL.size() > 1) {
            return; // both answer Ctrl+O and may undo each other: their own conflict, not Unified's
        }
        // With the viewer's panel hidden (Ctrl+O), Ctrl+F is Inventory Search's again. EMI's API does not tell that it is
        // hidden, so there the key stays EMI's.
        toggleViewers();
        check(ctx.computeOnClient(mc -> viewer.panel()) == null, "Ctrl+O hides the panel");
        if (!emi()) {
            hover(slot(0));
            ctrlF();
            check(inventorySearchFocused(), "Ctrl+F focuses Inventory Search while no viewer is shown");
            offhandKept();
            ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        }
        toggleViewers();
        check(ctx.computeOnClient(mc -> viewer.panel()) != null, "Ctrl+O shows it again");
        close();
        openAt("chest");
    }

    /**
     * Architectury 14 (Minecraft 1.21.2 and 1.21.3) reports a key's release as one more press, so there REI's own Ctrl+O
     * undoes itself (its MixinKeyboardHandler, 14.0.4; 15 is right). The scenario then sends the press alone.
     */
    private void toggleViewers() {
        boolean releaseIsPress = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("architectury")
                .map(mod -> mod.getMetadata().getVersion().getFriendlyString().startsWith("14.")).orElse(false);
        if (releaseIsPress) {
            control(InputConstants.KEY_O, 'o', InputConstants.PRESS);
        } else {
            control(InputConstants.KEY_O, 'o');
        }
        ctx.waitTicks(10);
    }

    private void ctrlF() {
        control(InputConstants.KEY_F, 'f');
        ctx.waitTicks(3);
    }

    /** Fabric's test input sends no modifiers, so the chord goes through the game's keyboard handler directly. */
    private void control(int key, int keycode, int... actions) {
        ctx.getInput().holdControl();
        ctx.runOnClient(mc -> {
            for (int action : actions.length > 0 ? actions : new int[] {InputConstants.PRESS, InputConstants.RELEASE}) {
                TestEra.key(mc, key, keycode, InputConstants.MOD_CONTROL, action);
            }
        });
        ctx.getInput().releaseControl();
    }

    /** With both installed Ctrl+F is JEI's own key; with REI alone Unified passes it to REI's field. */
    private Viewer answersCtrlF() {
        return Viewer.ALL.stream().filter(v -> v.name().equals("JEI")).findFirst().orElse(viewer);
    }

    private boolean inventorySearchFocused() {
        return ctx.computeOnClient(mc -> ((InventorySearchHolder) ClientEra.screen(mc)).qolUnified$searchSession().focused());
    }

    private void offhandKept() {
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)), "nothing was swapped into "
                + "the offhand");
    }

    /** Recipes and uses, by API and with the viewer's own keys over a slot; leaving returns to the container. */
    private void recipes() {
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
            leaveRecipes();
        }
        for (int key : new int[] {InputConstants.KEY_R, InputConstants.KEY_U}) {
            hover(slot(0));
            ctx.getInput().pressKey(key);
            ctx.waitTicks(5);
            // With both viewers either may answer the key.
            check(ctx.computeOnClient(mc -> Viewer.ALL.stream().anyMatch(Viewer::recipesOpen)),
                    "the viewer's " + (key == InputConstants.KEY_R ? "R" : "U") + " over a slot");
            leaveRecipes();
        }
    }

    private void leaveRecipes() {
        for (int i = 0; i < 3 && !ctx.computeOnClient(mc -> ClientEra.screen(mc) instanceof ContainerScreen); i++) {
            ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
            ctx.waitTicks(5);
        }
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc) instanceof ContainerScreen), "Escape returns to the chest");
    }

    /** Unified's tooltips, wheel transfer and tabs beside the open panel. */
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
        search("");
        // Mouse Tweaks: one wheel step over the stone moves one to the player.
        hover(slot(9));
        ctx.getInput().scroll(-1);
        ctx.waitTicks(10);
        int stone = ctx.computeOnClient(mc -> ((AbstractContainerScreen<?>) ClientEra.screen(mc)).getMenu().getSlot(9)
                .getItem().getCount());
        check(stone == 31, "the wheel over a slot is Mouse Tweaks': " + stone);
        ctx.getInput().scroll(1);
        ctx.waitTicks(10);
        click(centre(mc -> InventoryTabsHooks.session(ClientEra.screen(mc)).visibleButtons().getFirst()));
        ctx.waitTicks(5);
        check(viewShown(), "a tab shows its box with the panel open");
        shot("tab-selected");
    }

    // ---- Unified Settings ----

    private List<String> notices() {
        String name = viewer == null ? "" : FabricLoader.getInstance().getModContainer(viewer.modId()).orElseThrow()
                .getMetadata().getName();
        return ctx.computeOnClient(mc -> FeatureNotices.of("unified_search").stream().map(Component::getString)
                .filter(line -> line.startsWith(name)).toList());
    }

    private void settings() {
        for (int[] size : new int[][] {{1920, 1080, 2}, {1280, 720, 3}, {854, 480, 2}}) {
            window(size[0], size[1], size[2]);
            settingsShot();
        }
        window(1920, 1080, 2);
    }

    private void settingsShot() {
        close();
        ctx.runOnClient(mc -> {
            var settings = new UnifiedSettingsScreen(null);
            ClientEra.open(mc, settings);
            settings.select(QolUnifiedClient.MOD_ID, "unified_search");
        });
        ctx.waitTicks(5);
        shot("settings-" + ctx.computeOnClient(mc -> mc.options.languageCode + "-" + mc.getWindow().getScreenWidth()));
        close();
    }

    // ---- Helpers ----

    private List<String> search(String text) {
        long failures = emiSearchFailures();
        ctx.runOnClient(mc -> viewer.search(text));
        settle();
        // Two threads of EMI 1.1.24 fill one tag cache (EmiTagKey): now and then its search dies, EMI logs that and keeps
        // the old results. Only then, type again as a player would; any other wrong result still fails.
        for (int again = 0; again < 3 && emiSearchFailures() > failures; again++) {
            failures = emiSearchFailures();
            log("EMI's own search failed for '{}'; typing it again", text);
            ctx.runOnClient(mc -> viewer.search(""));
            settle();
            ctx.runOnClient(mc -> viewer.search(text));
            settle();
        }
        return results();
    }

    /** How often EMI logged that its own search thread failed; 0 without EMI. */
    private long emiSearchFailures() {
        if (!FabricLoader.getInstance().isModLoaded("emi")) {
            return 0;
        }
        java.nio.file.Path file = ctx.computeOnClient(mc -> mc.gameDirectory.toPath().resolve("logs/latest.log"));
        try (var lines = new java.io.BufferedReader(new java.io.InputStreamReader(
                java.nio.file.Files.newInputStream(file), java.nio.charset.StandardCharsets.UTF_8)).lines()) {
            return lines.filter(line -> line.contains("Error when attempting to search")).count();
        } catch (java.io.IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
    }

    private List<String> results() {
        return ctx.computeOnClient(mc -> viewer.results().stream().map(ViewersGameTest::id).distinct().toList());
    }

    private void settle() {
        ctx.waitTicks(15);
        // REI searches on its own threads; on a busy computer the list is still that of the former text.
        ctx.waitFor(mc -> !viewer.stillSearching(), 400);
        ctx.waitTicks(2);
    }

    private void ready() {
        ctx.waitFor(mc -> viewer.ready(), 1200);
        ctx.waitTicks(20);
    }

    private static String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private static List<String> head(List<String> list) {
        return list.subList(0, Math.min(6, list.size()));
    }

    /** Stands in front of the container, looks at it and uses it. */
    private void openAt(String stand) {
        close();
        cmd("tp @a " + (STANDS.indexOf(stand) * 8 + 0.5) + " 100 0.5 0 35");
        ctx.waitTicks(3);
        Predicate<Screen> open = stand.equals("shulker") ? s -> s instanceof ShulkerBoxScreen
                : s -> s instanceof ContainerScreen;
        ctx.getInput().pressKey(o -> o.keyUse);
        ctx.waitFor(mc -> open.test(ClientEra.screen(mc)), 100);
        ctx.waitTicks(10);
    }

    private boolean tabsShown() {
        return ctx.computeOnClient(mc -> {
            var tabs = InventoryTabsHooks.session(ClientEra.screen(mc));
            return tabs != null && tabs.shown();
        });
    }

    private boolean viewShown() {
        return ctx.computeOnClient(mc -> ContainerViews.active((AbstractContainerScreen<?>) ClientEra.screen(mc)) != null);
    }

    private int[] centre(java.util.function.Function<Minecraft, net.minecraft.client.gui.components.AbstractWidget> widget) {
        return ctx.computeOnClient(mc -> {
            var w = widget.apply(mc);
            return new int[] {w.getX() + w.getWidth() / 2, w.getY() + w.getHeight() / 2};
        });
    }

    private void window(int width, int height, int scale) {
        ctx.getInput().resizeWindow(width, height);
        guiScale(scale);
        ctx.waitTicks(5);
    }

    private void close() {
        ctx.runOnClient(mc -> {
            if (ClientEra.screen(mc) != null) {
                ClientEra.screen(mc).onClose();
            }
        });
        ctx.waitTicks(5);
    }

    private void type(String text) {
        for (char c : text.toCharArray()) {
            ctx.getInput().pressKey(ClientEra.KEYBOARD.getOrCreate(InputConstants.KEY_A + (c - 'a')));
            ctx.getInput().typeChar(c); // a real keystroke is the key and its character
            ctx.waitTick();
        }
    }

    private int[] slot(int menuSlot) {
        return ctx.computeOnClient(mc -> {
            var screen = (AbstractContainerScreen<?>) ClientEra.screen(mc);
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
        ctx.waitFor(mc -> reload.isDone() && ClientEra.overlay(mc) == null, 1200);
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
        ctx.takeScreenshot((viewer == null ? "none" : viewer.name().toLowerCase(java.util.Locale.ROOT)) + "-" + name);
    }

    private static void log(String message, Object... args) {
        LOGGER.info("[viewers] " + message, args);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
