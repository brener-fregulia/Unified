package unified.qol.dev;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.pack.PackFormat;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.client.era.ClientEra;
import unified.qol.QolUnifiedClient;
import unified.qol.core.CoreRuntime;
import unified.qol.core.FeatureState;
import unified.qol.dev.mixin.CreativeScreenAccess;
import unified.qol.dev.mixin.RecipeBookComponentAccess;
import unified.qol.dev.mixin.RecipeBookPageAccess;
import unified.qol.dev.mixin.RecipeBookScreenAccess;
import unified.test.era.TestEra;

/**
 * Development-only client game test for Unified Search (unified-search-v1.md §13.4), in a disposable singleplayer world
 * inside {@code build/run-gametest-unifiedsearch}. One game instance runs every scenario in turn: the creative
 * inventory with the feature off (vanilla baseline) and on, the recipe book in the 2×2 inventory grid and a crafting
 * table with and without the craftable filter, a host change (the operator items tab), language switches, a resource
 * pack overriding an English name, and switching the feature off and on. Queries are typed through the game's input;
 * results are read from the screens the player sees. Vanilla's results are compared entry by entry (same stack
 * objects, same order), never by item id alone.
 */
final class UnifiedSearchGameTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified_dev");
    private static final String ID = "unified_search";
    private static final String PACK = "unified_search_test";
    private static final String CRAFTING_TABLE = "0 100 2";

    private final ClientGameTestContext ctx;
    private TestServerContext server;

    UnifiedSearchGameTest(ClientGameTestContext ctx) {
        this.ctx = ctx;
    }

    void run() {
        on(core -> check(core.lifecycle().state(ID) == FeatureState.ACTIVE, "enabled by default"));
        on(core -> check(core.registry().require(ID).descriptor().settings().isEmpty(), "the switch only"));
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            server = world.getServer();
            TestEra.waitForChunks(world);
            server.runCommand("difficulty peaceful");
            server.runCommand(TestEra.gameRule("random_tick_speed", 0));
            server.runCommand("fill -3 99 -3 3 99 5 stone");
            server.runCommand("fill -3 100 -3 3 103 5 air");
            server.runCommand("tp @a 0.5 100 0.5 0 35");
            // A run interrupted earlier may have left the test pack selected in options.txt.
            if (ctx.computeOnClient(mc -> mc.getResourcePackRepository().getSelectedIds().contains("file/" + PACK))) {
                enablePack(false);
            }
            translations();
            language("pt_br");
            creative();
            hostChange();
            recipeBook();
            languages();
            resourcePack();
            switchOffAndOn();
        }
    }

    // ---- Scenarios ----

    /** The descriptor's texts exist in both languages (Settings shows them). */
    private void translations() {
        for (String code : List.of("pt_br", "en_us")) {
            language(code);
            String name = ctx.computeOnClient(mc -> Language.getInstance()
                    .getOrDefault("qol_unified.feature.unified_search.name"));
            check(name.equals(code.equals("pt_br") ? "Busca Unificada" : "Unified Search"), code + " name " + name);
            check(ctx.computeOnClient(mc -> Language.getInstance()
                    .has("qol_unified.feature.unified_search.description")), code + " description");
        }
    }

    /**
     * §4.1, C01–C24, C37–C39 in the creative inventory, Portuguese: each query once with the feature off (vanilla) and
     * once on; vanilla's entries must come first, unchanged and in order.
     */
    private void creative() {
        server.runCommand("gamemode creative @a");
        List<String> queries = List.of("elytra", "elitro", "elyrta", "eltyra", "isqueiro", "pederneira",
                "pedrneira", "picareta diamond", "picareta diamante", "diamond pickaxe", "bwo", "copper", "maca",
                "livro encantado", "test gem", "gema de teste", DevSearchItems.PROBE_LORE, "minecraft:elytra",
                "#minecraft:logs", "flint", "torch");
        openCreative(false);
        setEnabled(false);
        Map<String, List<ItemStack>> vanilla = new LinkedHashMap<>();
        for (String q : queries) {
            vanilla.put(q, creativeSearch(q));
        }
        List<ItemStack> emptyOff = creativeSearch("");
        setEnabled(true);
        Map<String, List<ItemStack>> unified = new LinkedHashMap<>();
        for (String q : queries) {
            List<ItemStack> r = creativeSearch(q);
            unified.put(q, r);
            List<ItemStack> v = vanilla.get(q);
            LOGGER.info("[unifiedsearch] creative '{}': vanilla {} {} / unified {} {}", q, v.size(), ids(v, 6),
                    r.size(), ids(r.subList(Math.min(v.size(), r.size()), r.size()), 8));
            vanillaFirst(q, v, r);
        }
        check(sameEntries(emptyOff, creativeSearch("")), "empty query: the tab, as vanilla");

        // Vanilla baselines the brief asks to observe, not assume (US0 predicted no Portuguese match for "elytra").
        check(!has(vanilla.get("elytra"), "minecraft:elytra"), "vanilla pt_br 'elytra' finds no Élitros");
        check(!has(vanilla.get("isqueiro"), "minecraft:flint_and_steel"), "vanilla: no alias");
        check(has(vanilla.get("pederneira"), "minecraft:flint_and_steel"), "vanilla finds the local name");

        check(has(unified.get("elytra"), "minecraft:elytra"), "C01 elytra → Élitros (English)");
        check(has(unified.get("elitro"), "minecraft:elytra"), "C03 elitro → Élitros (accents)");
        check(has(unified.get("elyrta"), "minecraft:elytra"), "C05 elyrta → Élitros (fuzzy, transposition)");
        check(has(unified.get("eltyra"), "minecraft:elytra"), "C06 eltyra → Élitros (fuzzy)");
        check(has(unified.get("isqueiro"), "minecraft:flint_and_steel"), "C08 isqueiro → Pederneira (alias)");
        check(has(unified.get("pedrneira"), "minecraft:flint_and_steel"), "C11 pedrneira → Pederneira (fuzzy)");
        check(has(unified.get("picareta diamond"), "minecraft:diamond_pickaxe"), "C20 mixed languages");
        check(has(unified.get("picareta diamante"), "minecraft:diamond_pickaxe"), "C17 two terms");
        check(!has(unified.get("picareta diamante"), "minecraft:diamond_sword"), "C17 not the sword");
        check(has(unified.get("diamond pickaxe"), "minecraft:diamond_pickaxe"), "C19 English");
        check(has(unified.get("flint"), "minecraft:flint") && has(unified.get("flint"), "minecraft:flint_and_steel"),
                "C12 flint → Flint, Flint and Steel");
        check(has(unified.get("torch"), "minecraft:torch") && has(unified.get("torch"), "minecraft:soul_torch"),
                "C36 torch → torches");
        // C22: three letters are never fuzzy; nothing is added.
        check(!has(unified.get("bwo"), "minecraft:bow"), "C22 bwo finds no Bow");
        check(sameEntries(vanilla.get("bwo"), unified.get("bwo")), "C22 bwo: vanilla's result only");
        // C24, C15: strong matches exist, so no fuzzy neighbours are added.
        check(!has(added(vanilla, unified, "copper"), "minecraft:hopper"), "C24 copper adds no hopper");
        check(has(unified.get("copper"), "minecraft:copper_ingot"), "C24 copper finds copper");
        List<ItemStack> maca = added(vanilla, unified, "maca");
        check(!has(maca, "minecraft:map") && !has(maca, "minecraft:filled_map"), "C15 maca adds no map");
        check(has(unified.get("maca"), "minecraft:apple") && has(unified.get("maca"), "minecraft:mace"),
                "C15 maca → Maçã, Maça");
        // Native results suppress the fuzzy fallback: vanilla finds the probe by its lore line, so Élitros (one
        // transposition away) is not added, while with no native result the same kind of typo finds it (C05).
        List<ItemStack> probe = vanilla.get(DevSearchItems.PROBE_LORE);
        check(probe.size() == 1 && has(probe, "minecraft:paper"), "vanilla finds the lore probe");
        check(sameEntries(probe, unified.get(DevSearchItems.PROBE_LORE)), "native results: no fuzzy Élitros");
        // C13, C14: identifier and tag queries are the host's.
        check(sameEntries(vanilla.get("minecraft:elytra"), unified.get("minecraft:elytra")), "C13 identifier");
        check(has(vanilla.get("minecraft:elytra"), "minecraft:elytra"), "C13 vanilla identifier search works");
        check(sameEntries(vanilla.get("#minecraft:logs"), unified.get("#minecraft:logs")), "C14 tag");
        check(has(vanilla.get("#minecraft:logs"), "minecraft:oak_log"), "C14 vanilla tag search works");
        // C37: every enchanted book variant of the tab, each once.
        int books = ctx.computeOnClient(mc -> count(new ArrayList<>(CreativeModeTabs.searchTab().getDisplayItems()),
                "minecraft:enchanted_book"));
        check(books > 10 && count(unified.get("livro encantado"), "minecraft:enchanted_book") == books,
                "C37 all " + books + " enchanted book variants");
        // C38: modded item, English from its mod's language file.
        check(!has(vanilla.get("test gem"), "qol_unified_dev:test_gem"), "vanilla pt_br: no 'test gem'");
        check(has(unified.get("test gem"), "qol_unified_dev:test_gem"), "C38 test gem → Gema de Teste");
        check(has(vanilla.get("gema de teste"), "qol_unified_dev:test_gem"), "modded local name, vanilla");
        shot("01-creative-elytra", () -> creativeSearch("elytra"));
        close();
    }

    /** §9: the creative tab is rebuilt (operator items tab on/off); a snapshot of the old contents is never used. */
    private void hostChange() {
        // The operator items tab needs operator rights; /op exists on dedicated servers only (test world only).
        server.runOnServer(s -> s.getPlayerList().getPlayers().forEach(p -> s.getPlayerList()
                .op(new net.minecraft.server.players.NameAndId(p.getGameProfile()))));
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> mc.player.canUseGameMasterBlocks()), "player may use operator blocks");
        openCreative(false);
        check(!has(creativeSearch("command block"), "minecraft:command_block"), "operator tab off: no command block");
        close();
        openCreative(true);
        List<ItemStack> on = creativeSearch("command block");
        check(has(on, "minecraft:command_block"), "operator tab on: rebuilt, English 'command block' finds it");
        close();
        openCreative(false);
        check(!has(creativeSearch("command block"), "minecraft:command_block"), "off again: the old entry is gone");
        close();
    }

    /** §4.2, C40, C41 in the recipe book (survival), Portuguese. */
    private void recipeBook() {
        server.runCommand("gamemode survival @a");
        server.runCommand("clear @a");
        server.runCommand("recipe take @a *");
        for (String recipe : List.of("flint_and_steel", "iron_boots", "oak_button", "diamond_pickaxe", "torch")) {
            server.runCommand("recipe give @a minecraft:" + recipe);
        }
        ctx.waitTicks(5);
        openInventoryBook();
        setFiltering(false);
        Map<String, List<String>> off = new LinkedHashMap<>();
        Map<String, List<String>> on = new LinkedHashMap<>();
        List<String> queries = List.of("isqueiro", "flint and steel", "pederneira", "pedrneira", "botas", "elytra",
                "minecraft:flint_and_steel", "tocha", "torch");
        setEnabled(false);
        reopenInventoryBook();
        for (String q : queries) {
            off.put(q, recipeSearch(q));
        }
        setEnabled(true);
        reopenInventoryBook();
        for (String q : queries) {
            on.put(q, recipeSearch(q));
            LOGGER.info("[unifiedsearch] recipe book 2x2 '{}': vanilla {} / unified {}", q, off.get(q), on.get(q));
            check(on.get(q).containsAll(off.get(q)), "recipe book keeps vanilla's results for '" + q + "'");
            check(inBookOrder(), "recipe book order is the book's for '" + q + "'");
        }
        check(!off.get("isqueiro").contains("minecraft:flint_and_steel"), "vanilla recipe book: no alias");
        check(on.get("isqueiro").contains("minecraft:flint_and_steel"), "alias in the recipe book");
        check(on.get("flint and steel").contains("minecraft:flint_and_steel"), "English in the recipe book");
        check(off.get("pederneira").contains("minecraft:flint_and_steel"), "vanilla local name");
        check(on.get("pedrneira").contains("minecraft:flint_and_steel"), "typo in the recipe book");
        check(on.get("torch").contains("minecraft:torch"), "English torch");
        check(on.get("elytra").isEmpty() && off.get("elytra").isEmpty(), "C41 no recipe invented for elytra");
        check(on.get("minecraft:flint_and_steel").equals(off.get("minecraft:flint_and_steel")), "identifier");
        // Eligibility (§4.2): in the 2×2 grid vanilla's "botas" match (Iron Boots, 3×3) cannot be shown, so it
        // does not count as a host result; the fuzzy fallback runs among what can be shown and finds the Oak
        // Button ("Botão", one edit). Iron Boots never appear here, and Unified did not reveal them.
        check(off.get("botas").isEmpty(), "vanilla 2×2: iron boots hidden");
        check(!on.get("botas").contains("minecraft:iron_boots"), "2×2: iron boots still hidden");
        check(on.get("botas").contains("minecraft:oak_button"), "2×2: eligible fuzzy match found");
        // Unknown recipes stay hidden: the elytra has none, and a known-but-taken recipe disappears.
        server.runCommand("recipe take @a minecraft:oak_button");
        ctx.waitTicks(5);
        reopenInventoryBook();
        check(!recipeSearch("botao").contains("minecraft:oak_button"), "an unknown recipe is not revealed");
        check(!recipeSearch("oak button").contains("minecraft:oak_button"), "not even by its English name");
        server.runCommand("recipe give @a minecraft:oak_button");
        ctx.waitTicks(5);
        reopenInventoryBook();
        // C40: craftable only, no materials → nothing; with materials → found by its alias.
        setFiltering(true);
        check(!recipeSearch("isqueiro").contains("minecraft:flint_and_steel"), "C40 craftable filter kept");
        check(recipeSearch("pedrneira").isEmpty(), "craftable filter: no fuzzy result either");
        server.runCommand("give @a iron_ingot");
        server.runCommand("give @a flint");
        ctx.waitTicks(5);
        check(shownIds().contains("minecraft:flint_and_steel"), "materials: Pederneira now craftable and shown");
        recipeSearch("");
        check(recipeSearch("isqueiro").contains("minecraft:flint_and_steel"), "alias with the filter on");
        shot("02-recipe-book-isqueiro", () -> recipeSearch("isqueiro"));
        setFiltering(false);
        close();
        server.runCommand("clear @a");
        // 3×3 crafting table: Iron Boots are eligible and found by vanilla, so the fuzzy fallback does not run.
        server.runCommand("setblock " + CRAFTING_TABLE + " crafting_table");
        server.runCommand("tp @a 0.5 100 0.5 0 35");
        ctx.waitTicks(3);
        ctx.getInput().pressKey(o -> o.keyUse);
        ctx.waitFor(mc -> ClientEra.screen(mc) instanceof CraftingScreen);
        ctx.waitTicks(3);
        showBook();
        List<String> table = recipeSearch("botas");
        LOGGER.info("[unifiedsearch] recipe book 3x3 'botas': {}", table);
        check(table.contains("minecraft:iron_boots"), "3×3: vanilla finds Iron Boots");
        check(!table.contains("minecraft:oak_button"), "3×3: native result suppresses the fuzzy fallback");
        check(recipeSearch("picareta diamond").contains("minecraft:diamond_pickaxe"), "3×3: mixed languages");
        close();
        server.runCommand("setblock " + CRAFTING_TABLE + " air");
    }

    /** C42 and §9: a language switch makes every snapshot stale; no term of the previous language remains. */
    private void languages() {
        server.runCommand("gamemode creative @a");
        language("en_us");
        openCreative(false);
        check(!has(creativeSearch("pederneira"), "minecraft:flint_and_steel"), "C42 English only after the switch");
        check(!has(creativeSearch("isqueiro"), "minecraft:flint_and_steel"), "pt_br alias not used in English");
        check(has(creativeSearch("elytra"), "minecraft:elytra"), "English active: vanilla finds Elytra");
        check(has(creativeSearch("diamnod"), "minecraft:diamond"), "C26 English fuzzy");
        check(has(creativeSearch("totme"), "minecraft:totem_of_undying"), "C27 English fuzzy");
        close();
        language("pt_br");
        openCreative(false);
        check(has(creativeSearch("isqueiro"), "minecraft:flint_and_steel"), "back to pt_br: alias again");
        check(has(creativeSearch("elytra"), "minecraft:elytra"), "back to pt_br: English again");
        close();
    }

    /**
     * §6.2, §9: a resource pack overriding the English name of the Elytra; after the reload Unified searches the
     * pack's name and no longer the old one.
     */
    private void resourcePack() {
        writePack("Wingsuit Test");
        enablePack(true);
        openCreative(false);
        check(has(creativeSearch("wingsuit"), "minecraft:elytra"), "pack's English name is searched");
        check(!has(creativeSearch("elytra"), "minecraft:elytra"), "the overridden English name is gone");
        check(has(creativeSearch("elitros"), "minecraft:elytra"), "local name unchanged");
        shot("03-resource-pack-wingsuit", () -> creativeSearch("wingsuit"));
        close();
        enablePack(false);
        openCreative(false);
        check(!has(creativeSearch("wingsuit"), "minecraft:elytra"), "pack removed: its name is gone");
        check(has(creativeSearch("elytra"), "minecraft:elytra"), "pack removed: vanilla English again");
        close();
    }

    /** C39, §16: switched off, every interface is vanilla; on again, without a restart, Unified results return. */
    private void switchOffAndOn() {
        openCreative(false);
        setEnabled(false);
        List<ItemStack> off = creativeSearch("elytra");
        check(!has(off, "minecraft:elytra"), "C39 off: vanilla result (no Élitros)");
        on(core -> check(core.lifecycle().state(ID) == FeatureState.INACTIVE, "inactive"));
        Path config = ctx.computeOnClient(mc -> mc.gameDirectory.toPath().resolve("config/qol_unified/config.json"));
        check(readConfig(config).contains("\"unified_search\""), "the choice is saved in the QoL configuration");
        setEnabled(true);
        check(has(creativeSearch("elytra"), "minecraft:elytra"), "on again: Élitros without a restart");
        check(has(creativeSearch("isqueiro"), "minecraft:flint_and_steel"), "on again: aliases loaded again");
        close();
        language("en_us");
    }

    // ---- Creative helpers ----

    private void openCreative(boolean operatorTab) {
        close();
        ctx.setScreen(() -> {
            Minecraft mc = Minecraft.getInstance();
            return new CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), operatorTab);
        });
        ctx.waitForScreen(CreativeModeInventoryScreen.class);
        ctx.runOnClient(mc -> ((CreativeScreenAccess) ClientEra.screen(mc)).qolDev$selectTab(CreativeModeTabs.searchTab()));
        ctx.waitTicks(2);
        clickSearchBox();
    }

    /**
     * A player's left click on the creative search box. Minecraft 26.4 focuses the box when a click is released inside
     * the screen, no longer when the search tab is selected (26.3 did both), so the test clicks like a player does.
     */
    private void clickSearchBox() {
        int[] at = ctx.computeOnClient(mc -> {
            var box = ((CreativeScreenAccess) ClientEra.screen(mc)).qolDev$searchBox();
            return new int[] {box.getX() + 4, box.getY() + 4};
        });
        double scale = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos(at[0] * scale, at[1] * scale);
        ctx.waitTicks(1);
        ctx.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTicks(1);
        check(ctx.computeOnClient(mc -> ((CreativeScreenAccess) ClientEra.screen(mc)).qolDev$searchBox().isFocused()),
                "the creative search box is focused after a click on it");
    }

    /** Clears the box, types {@code query} through the game's input and returns the shown stacks (same objects). */
    private List<ItemStack> creativeSearch(String query) {
        ctx.runOnClient(mc -> {
            CreativeScreenAccess screen = (CreativeScreenAccess) ClientEra.screen(mc);
            screen.qolDev$searchBox().setValue("");
            screen.qolDev$refreshSearchResults();
        });
        if (!query.isEmpty()) {
            ctx.getInput().typeChars(query);
        }
        ctx.waitTicks(1);
        return ctx.computeOnClient(mc -> {
            var box = ((CreativeScreenAccess) ClientEra.screen(mc)).qolDev$searchBox();
            check(box.getValue().equals(query), "typed (box '" + box.getValue() + "', expected '" + query
                    + "', focused " + box.isFocused() + ", screen " + ClientEra.screen(mc).getClass().getSimpleName() + ")");
            return new ArrayList<>(((CreativeModeInventoryScreen) ClientEra.screen(mc)).getMenu().items);
        });
    }

    /** Vanilla's entries first, the same objects in the same order; no entry twice. */
    private static void vanillaFirst(String query, List<ItemStack> vanilla, List<ItemStack> unified) {
        check(unified.size() >= vanilla.size(), "'" + query + "' lost vanilla results");
        for (int i = 0; i < vanilla.size(); i++) {
            check(unified.get(i) == vanilla.get(i), "'" + query + "' vanilla entry " + i + " changed or moved");
        }
        Set<ItemStack> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (ItemStack stack : unified) {
            check(seen.add(stack), "'" + query + "' shows an entry twice");
        }
    }

    private static List<ItemStack> added(Map<String, List<ItemStack>> vanilla, Map<String, List<ItemStack>> unified,
            String query) {
        List<ItemStack> r = unified.get(query);
        return r.subList(vanilla.get(query).size(), r.size());
    }

    private static boolean sameEntries(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            if (a.get(i) != b.get(i)) {
                return false;
            }
        }
        return true;
    }

    private static String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private static boolean has(List<ItemStack> stacks, String id) {
        return stacks.stream().anyMatch(s -> id(s).equals(id));
    }

    private static int count(List<ItemStack> stacks, String id) {
        return (int) stacks.stream().filter(s -> id(s).equals(id)).count();
    }

    private static List<String> ids(List<ItemStack> stacks, int max) {
        return stacks.stream().limit(max).map(UnifiedSearchGameTest::id).toList();
    }

    // ---- Recipe book helpers ----

    private void openInventoryBook() {
        close();
        ctx.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
        ctx.waitForScreen(InventoryScreen.class);
        ctx.waitTicks(2);
        showBook();
    }

    private void reopenInventoryBook() {
        openInventoryBook();
        recipeSearch("");
    }

    private void showBook() {
        ctx.runOnClient(mc -> {
            RecipeBookComponent<?> book = book(mc);
            if (!book.isVisible()) {
                book.toggleVisibility();
            }
        });
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> book(mc).isVisible()), "recipe book open");
    }

    private void setFiltering(boolean craftableOnly) {
        ctx.runOnClient(mc -> {
            RecipeBookComponentAccess book = (RecipeBookComponentAccess) book(mc);
            if (book.qolDev$isFiltering() != craftableOnly) {
                book.qolDev$toggleFiltering();
            }
        });
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> ((RecipeBookComponentAccess) book(mc)).qolDev$isFiltering()) == craftableOnly,
                "craftable filter " + craftableOnly);
    }

    /** Sets the book's search text as typing does and returns the result items of the collections shown. */
    private List<String> recipeSearch(String query) {
        ctx.runOnClient(mc -> {
            RecipeBookComponentAccess book = (RecipeBookComponentAccess) book(mc);
            book.qolDev$searchBox().setValue(query);
            book.qolDev$checkSearchStringUpdate();
        });
        ctx.waitTicks(1);
        return shownIds();
    }

    private List<String> shownIds() {
        return ctx.computeOnClient(mc -> {
            var context = SlotDisplayContext.fromLevel(mc.level);
            List<String> out = new ArrayList<>();
            for (RecipeCollection collection : shown(mc)) {
                for (var recipe : collection.getRecipes()) {
                    for (ItemStack result : recipe.resultItems(context)) {
                        String id = id(result);
                        if (!out.contains(id)) {
                            out.add(id);
                        }
                    }
                }
            }
            return out;
        });
    }

    /** The shown collections appear in the client recipe book's own order (Unified never reorders). */
    private boolean inBookOrder() {
        return ctx.computeOnClient(mc -> {
            List<RecipeCollection> all = mc.player.getRecipeBook().getCollections();
            int last = -1;
            for (RecipeCollection c : shown(mc)) {
                int at = -1;
                for (int i = 0; i < all.size(); i++) {
                    if (all.get(i) == c) {
                        at = i;
                        break;
                    }
                }
                if (at < 0 || at < last) {
                    return false;
                }
                last = at;
            }
            return true;
        });
    }

    private static List<RecipeCollection> shown(Minecraft mc) {
        var page = ((RecipeBookComponentAccess) book(mc)).qolDev$page();
        return List.copyOf(((RecipeBookPageAccess) page).qolDev$collections());
    }

    private static RecipeBookComponent<?> book(Minecraft mc) {
        AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) ClientEra.screen(mc);
        return ((RecipeBookScreenAccess) screen).qolDev$recipeBook();
    }

    // ---- Language, resource pack, switch ----

    private void language(String code) {
        close();
        ctx.runOnClient(mc -> {
            mc.options.languageCode = code;
            mc.getLanguageManager().setSelected(code);
        });
        reload();
        check(ctx.computeOnClient(mc -> mc.getLanguageManager().getSelected()).equals(code), "language " + code);
    }

    private void reload() {
        CompletableFuture<Void> reload = ctx.computeOnClient(mc -> mc.reloadResourcePacks());
        ctx.waitFor(mc -> reload.isDone() && ClientEra.overlay(mc) == null, 1200);
        ctx.waitTicks(5);
    }

    private void writePack(String elytraName) {
        Path dir = ctx.computeOnClient(mc -> mc.getResourcePackDirectory().resolve(PACK));
        PackFormat format = SharedConstants.getCurrentVersion().packVersion(PackType.CLIENT_RESOURCES);
        String version = "[" + format.major() + ", " + format.minor() + "]";
        try {
            Files.createDirectories(dir.resolve("assets/minecraft/lang"));
            Files.writeString(dir.resolve("pack.mcmeta"), "{\"pack\": {\"description\": \"Unified Search test\", "
                    + "\"min_format\": " + version + ", \"max_format\": " + version + "}}", StandardCharsets.UTF_8);
            Files.writeString(dir.resolve("assets/minecraft/lang/en_us.json"),
                    "{\"item.minecraft.elytra\": \"" + elytraName + "\"}", StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new AssertionError("test resource pack", e);
        }
    }

    private void enablePack(boolean enabled) {
        close();
        String id = "file/" + PACK;
        ctx.runOnClient(mc -> {
            var packs = mc.getResourcePackRepository();
            packs.reload();
            check(packs.isAvailable(id), "test pack available: " + packs.getAvailableIds());
            if (enabled) {
                packs.addPack(id);
            } else {
                packs.removePack(id);
            }
        });
        reload();
        boolean selected = ctx.computeOnClient(mc -> mc.getResourcePackRepository().getSelectedIds().contains(id));
        check(selected == enabled, "test pack selected " + enabled);
    }

    private void setEnabled(boolean enabled) {
        on(core -> core.saveAndApply(Map.of(ID, core.choices().get(ID).withEnabled(enabled))));
        ctx.waitTicks(1);
        on(core -> check((core.lifecycle().state(ID) == FeatureState.ACTIVE) == enabled, "switch " + enabled));
    }

    private static String readConfig(Path config) {
        try {
            return Files.readString(config, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new AssertionError("configuration file", e);
        }
    }

    private void close() {
        ctx.runOnClient(mc -> {
            if (ClientEra.screen(mc) != null) {
                ClientEra.screen(mc).onClose();
            }
        });
        ctx.waitTicks(2);
    }

    private void on(Consumer<CoreRuntime> action) {
        ctx.runOnClient(mc -> action.accept(QolUnifiedClient.core()));
    }

    private void shot(String name, Runnable show) {
        show.run();
        ctx.takeScreenshot("unifiedsearch-" + name);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
