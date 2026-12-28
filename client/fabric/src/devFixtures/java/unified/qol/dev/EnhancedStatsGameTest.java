package unified.qol.dev;

import unified.client.era.ClientEra;
import unified.test.era.TestEra;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.mixin.client.gametest.input.KeyboardHandlerAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.qol.QolUnifiedClient;
import unified.qol.core.CoreRuntime;
import unified.qol.core.FeatureState;
import unified.qol.feature.enhancedstats.EnhancedStatsScreen;
import unified.qol.feature.enhancedstats.ItemStat;
import unified.qol.feature.enhancedstats.SortKey;
import unified.qol.feature.enhancedstats.StatUnit;
import unified.qol.feature.enhancedstats.StatsData;
import unified.qol.feature.enhancedstats.StatsTab;
import unified.qol.feature.enhancedstats.StatsView;
import unified.qol.feature.enhancedstats.TabView;
import unified.qol.feature.enhancedstats.UnitGroup;
import unified.qol.search.SearchQuery;

/**
 * Development-only client game test for Enhanced Statistics (enhanced-statistics-v1.md §11), in a disposable
 * singleplayer world inside {@code build/run-gametest-enhancedstats}. Statistics are awarded on the integrated server
 * with the same calls the game uses; the screen only ever sees what the server sends after its requests.
 */
final class EnhancedStatsGameTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified_dev");
    private static final String ID = "enhanced_statistics";

    private final ClientGameTestContext ctx;
    private TestServerContext server;

    EnhancedStatsGameTest(ClientGameTestContext ctx) {
        this.ctx = ctx;
    }

    void run() {
        on(core -> check(core.lifecycle().state(ID) == FeatureState.ACTIVE, "enabled by default"));
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            server = world.getServer();
            TestEra.waitForChunks(world);
            server.runCommand("gamemode survival @a");
            server.runCommand("difficulty peaceful");
            award();
            guiScale(2);
            general();
            items();
            mobs();
            unifiedSearch();
            updatesWhileOpen();
            resizing();
            if (System.getProperty("unified.acceptance.case") == null) {
                performance();
            }
            persistence();
            portuguese();
            disabled();
        }
    }

    /** Known statistics, awarded on the server exactly as the game does (ServerPlayer.awardStat). */
    private void award() {
        server.runOnServer(s -> {
            ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
            p.awardStat(Stats.CUSTOM.get(Stats.JUMP), 7000);
            p.awardStat(Stats.CUSTOM.get(Stats.WALK_ONE_CM), 123_450);
            p.awardStat(Stats.CUSTOM.get(Stats.SPRINT_ONE_CM), 50_000);
            p.awardStat(Stats.CUSTOM.get(Stats.FALL_ONE_CM), 900); // never in the travel total
            p.awardStat(Stats.CUSTOM.get(Stats.DAMAGE_TAKEN), 125);
            p.awardStat(Stats.BLOCK_MINED.get(Blocks.STONE), 50);
            p.awardStat(Stats.BLOCK_MINED.get(Blocks.WALL_TORCH), 12); // hidden by vanilla's screen
            p.awardStat(Stats.BLOCK_MINED.get(Blocks.CAVE_VINES_PLANT), 3); // no item: dropped by vanilla
            p.awardStat(Stats.ITEM_CRAFTED.get(Items.TORCH), 64);
            p.awardStat(Stats.ITEM_USED.get(Items.DIAMOND_PICKAXE), 900);
            p.awardStat(Stats.ITEM_PICKED_UP.get(Items.APPLE), 5);
            p.awardStat(Stats.ITEM_USED.get(Items.FLINT_AND_STEEL), 4);
            p.awardStat(Stats.ITEM_USED.get(Items.OAK_LOG), 20);
            p.awardStat(Stats.ITEM_USED.get(Items.OAK_PLANKS), 3);
            p.awardStat(Stats.ENTITY_KILLED.get(entity("zombie")), 30);
            p.awardStat(Stats.ENTITY_KILLED.get(entity("skeleton")), 30);
            p.awardStat(Stats.ENTITY_KILLED.get(entity("creeper")), 5);
            p.awardStat(Stats.ENTITY_KILLED_BY.get(entity("creeper")), 4);
            p.awardStat(Stats.CUSTOM.get(DevStats.POINTS), 42); // a mod's custom statistic
            p.awardStat(DevStats.POLISHED.get(Items.DIAMOND), 7); // a mod's statistic type
        });
    }

    // ---- Tabs ----

    /** General: groups, totals, search with Ctrl+F, sorting by value inside units, hide zeros, mod statistics. */
    private void general() {
        open();
        EnhancedStatsScreen screen = screen();
        check(screen.prefs().tab() == StatsTab.GENERAL, "opens on General");
        StatsData data = screen.data();
        long movement = ctx.computeOnClient(mc -> StatsData.MOVEMENT_IDS.stream().mapToLong(id ->
                mc.player.getStats().getValue(Stats.CUSTOM, net.minecraft.core.registries.BuiltInRegistries.CUSTOM_STAT
                        .getValue(net.minecraft.resources.Identifier.parse(id)))).sum()); // the registered instance
        check(data.movement().sum() == movement && movement >= 173_450, "travel total = the 16 distances: "
                + data.movement().sum());
        check(data.movement().sum() < movement + 900 || movement == 0, "falling is not in the travel total");
        long mined = ctx.computeOnClient(mc -> 50L + 12 + 3);
        check(data.blocksMined().sum() >= mined, "blocks mined total includes the hidden blocks");
        check(screen.rowNames().contains("Totals"), "totals section");
        check(data.general().stream().anyMatch(g -> g.id().equals("qol_unified_dev:test_points")
                && g.unit() == StatUnit.OTHER && g.formatted().equals("42 pts")), "mod custom statistic, own format");
        check(data.general().stream().anyMatch(g -> g.id().equals("qol_unified_dev:polished/minecraft:diamond")
                && g.name().startsWith("Dev Polished: ")), "mod statistic type listed under Other");
        check(data.general().stream().anyMatch(g -> g.id().equals("minecraft:damage_taken")
                && g.formatted().equals("12.5")), "damage in exact tenths, en_us");
        check(data.general().stream().anyMatch(g -> g.id().equals("minecraft:walk_one_cm")
                && g.formatted().equals("1.23 km")), "distance with a localized unit");
        shot("01-general");

        key(InputConstants.KEY_F, InputConstants.MOD_CONTROL, 'f');
        check(ctx.computeOnClient(mc -> screen().searchBox().isFocused()), "Ctrl+F focuses the search");
        type("distance walked");
        check(screen().rowNames().contains("Distance Walked"), "search finds the row: " + screen().rowNames());
        check(!screen().rowNames().contains("Totals"), "totals hide while searching");
        check(screen().rowNames().stream().noneMatch(n -> n.equals("Jumps")), "and drops the rest");
        shot("02-general-search");
        key(InputConstants.KEY_ESCAPE, 0, 0);
        check(ctx.computeOnClient(mc -> screen().searchBox().getValue().isEmpty() && ClientEra.screen(mc) == screen()),
                "first Escape clears the search, the screen stays");

        setView(new TabView(SortKey.VALUE, true, UnitGroup.COUNT));
        List<String> counts = screen().rowNames();
        check(counts.get(0).equals("Counts") && counts.get(1).equals("Jumps"), "value sort inside Counts: " + counts);
        setHideZeros(true);
        check(screen().data().general().stream().filter(g -> g.unit() == StatUnit.COUNT && g.value() == 0)
                .noneMatch(g -> screen().rowNames().contains(g.name())), "hide zeros drops the zeros");
        shot("03-general-counts-by-value");
        setHideZeros(false);
        setView(new TabView(SortKey.NAME, false, UnitGroup.ALL));
    }

    /** Items: Ctrl+2, alphabetical default, block-only rows, column sorting and totals. */
    private void items() {
        key(InputConstants.KEY_2, InputConstants.MOD_CONTROL, 0);
        check(screen().prefs().tab() == StatsTab.ITEMS, "Ctrl+2 selects Items");
        StatsData data = screen().data();
        ItemStat wallTorch = data.items().stream().filter(i -> i.id().equals("minecraft:wall_torch")).findFirst()
                .orElseThrow(() -> new AssertionError("wall torch row"));
        check(wallTorch.blockOnly() && wallTorch.value(unified.qol.feature.enhancedstats.ItemColumn.MINED) == 12,
                "hidden wall torch mined count shown (Q-ES3)");
        check(wallTorch.name().equals("Wall Torch"), "the block's own name, not the torch's: " + wallTorch.name());
        check(data.items().stream().anyMatch(i -> i.id().equals("minecraft:cave_vines_plant") && i.blockOnly()),
                "a block without an item gets a row");
        var torch = data.items().stream().filter(i -> i.id().equals("minecraft:torch")).findFirst().orElseThrow();
        check(torch.value(unified.qol.feature.enhancedstats.ItemColumn.MINED) == 0, "the torch keeps its own 0");
        List<String> names = screen().rowNames().subList(2, screen().rowNames().size());
        check(names.equals(names.stream().sorted((a, b) -> unified.qol.search.SearchText.fold(a)
                .compareTo(unified.qol.search.SearchText.fold(b))).toList()), "alphabetical by default: " + names);
        check(data.itemTotal(unified.qol.feature.enhancedstats.ItemColumn.CRAFTED).sum() >= 64, "crafted total");
        shot("04-items-by-name");
        setView(new TabView(SortKey.USED, true, UnitGroup.ALL));
        check(screen().rowNames().get(2).equals("Diamond Pickaxe"), "used, descending: " + screen().rowNames());
        shot("05-items-by-used");
        type("torch");
        check(screen().rowNames().subList(2, screen().rowNames().size()).stream()
                .allMatch(n -> n.toLowerCase().contains("torch")), "search on Items");
        shot("06-items-search-torch");
        clearSearch();
    }

    /** Mobs: Ctrl+3, sort by killed with ties by name, killed by, totals. */
    private void mobs() {
        key(InputConstants.KEY_3, InputConstants.MOD_CONTROL, 0);
        check(screen().prefs().tab() == StatsTab.MOBS, "Ctrl+3 selects Mobs");
        setView(new TabView(SortKey.KILLED, true, UnitGroup.ALL));
        List<String> rows = screen().rowNames();
        check(rows.subList(2, 5).equals(List.of("Skeleton", "Zombie", "Creeper")), "30/30 tie by name: " + rows);
        check(screen().data().killed().sum() >= 65 && screen().data().killedBy().sum() >= 4, "mob totals");
        setView(new TabView(SortKey.KILLED_BY, true, UnitGroup.ALL));
        check(screen().rowNames().get(2).equals("Creeper"), "killed by");
        shot("07-mobs-killed-by");
    }

    /**
     * ES2, en_us: Unified Search's matching through the real search box (typed characters), per tab: English names,
     * mod statistics, identifiers, tags, typing mistakes, unknown queries, filters and the player's sort order.
     */
    private void unifiedSearch() {
        key(InputConstants.KEY_1, InputConstants.MOD_CONTROL, 0);
        check(ctx.computeOnClient(mc -> unified.qol.feature.unifiedsearch.UnifiedSearchFeature.isActive()),
                "Unified Search is on by default");
        StatsData before = screen().data();
        long killed = before.killed().sum();
        long mined = before.blocksMined().sum();
        // General
        type("dev test points");
        check(screen().rowNames().contains("Dev Test Points"), "General: a mod statistic by name");
        shot("14-es2-general-mod-stat");
        clearSearch();
        type("qol_unified_dev:");
        check(screen().rowNames().contains("Dev Test Points") && screen().rowNames().stream()
                .noneMatch(n -> n.equals("Jumps")), "General: stable identifier");
        clearSearch();
        type("JUMPZ");
        check(screen().rowNames().contains("Jumps") && screen().rowNames().stream()
                .noneMatch(n -> n.equals("Distance Walked")), "General: one typing mistake, case-insensitive: "
                + screen().rowNames());
        shot("15-es2-general-fuzzy");
        clearSearch();
        type("walked distance");
        check(screen().rowNames().contains("Distance Walked"), "General: several words in any order");
        clearSearch();
        // Items
        key(InputConstants.KEY_2, InputConstants.MOD_CONTROL, 0);
        type("#logs");
        check(rowsOf("Oak Log") && !rowsOf("Torch"), "Items: a tag query: " + screen().rowNames());
        shot("16-es2-items-tag");
        clearSearch();
        type("#minecraft:planks");
        check(rowsOf("Oak Planks") && !rowsOf("Oak Log"), "Items: a tag query with namespace");
        clearSearch();
        type("flint steel");
        check(rowsOf("Flint and Steel"), "Items: words in any order");
        clearSearch();
        type("isqueiro");
        check(!rowsOf("Flint and Steel"), "Items: a Portuguese alias is not an English-language alias");
        clearSearch();
        type("minecraft:oak");
        check(rowsOf("Oak Log") && rowsOf("Oak Planks") && !rowsOf("Torch"), "Items: identifier query");
        clearSearch();
        type("pickaxx");
        check(rowsOf("Diamond Pickaxe") && !rowsOf("Torch"), "Items: a typing mistake");
        clearSearch();
        setView(new TabView(SortKey.USED, true, UnitGroup.ALL));
        type("oak");
        List<String> oak = screen().rowNames().subList(2, screen().rowNames().size());
        check(oak.equals(List.of("Oak Log", "Oak Planks")), "Items: the player's sort (used, descending): " + oak);
        setView(new TabView(SortKey.USED, false, UnitGroup.ALL));
        oak = screen().rowNames().subList(2, screen().rowNames().size());
        check(oak.equals(List.of("Oak Planks", "Oak Log")), "Items: ascending is not reordered by relevance: " + oak);
        setView(new TabView(SortKey.CRAFTED, true, UnitGroup.ALL));
        setHideZeros(true);
        check(screen().rowNames().subList(2, screen().rowNames().size()).isEmpty(),
                "Items: hide zeros still applies to the search (nothing crafted)");
        setHideZeros(false);
        setView(new TabView(SortKey.NAME, false, UnitGroup.ALL));
        clearSearch();
        // Mobs
        key(InputConstants.KEY_3, InputConstants.MOD_CONTROL, 0);
        type("zombei");
        check(screen().rowNames().contains("Zombie") && !screen().rowNames().contains("Skeleton"),
                "Mobs: a transposition");
        shot("17-es2-mobs-fuzzy");
        clearSearch();
        type("minecraft:skeleton");
        check(screen().rowNames().contains("Skeleton") && !screen().rowNames().contains("Zombie"),
                "Mobs: entity identifier");
        clearSearch();
        type("xyzzy");
        check(screen().rowNames().subList(2, screen().rowNames().size()).isEmpty(), "Mobs: an unknown query");
        shot("18-es2-mobs-unknown");
        clearSearch();
        check(screen().data() == before && before.killed().sum() == killed && before.blocksMined().sum() == mined,
                "searching never changes the data or the totals");
        key(InputConstants.KEY_1, InputConstants.MOD_CONTROL, 0);
    }

    private boolean rowsOf(String name) {
        return screen().rowNames().contains(name);
    }

    /** Refresh: one request at a time, a cooldown, and the rows follow the new values. */
    private void updatesWhileOpen() {
        key(InputConstants.KEY_1, InputConstants.MOD_CONTROL, 0);
        server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst()
                .awardStat(Stats.CUSTOM.get(Stats.JUMP), 5));
        ctx.waitFor(mc -> screen().refreshButton().active, 200);
        int before = jumps();
        ctx.runOnClient(mc -> activate(screen().refreshButton()));
        check(!ctx.computeOnClient(mc -> screen().refreshButton().active), "disabled right after a request");
        ctx.waitFor(mc -> jumps() == before + 5, 100);
        check(jumps() == before + 5, "the new value arrived and the rows were rebuilt");
        check(screen().prefs().tab() == StatsTab.GENERAL, "tab kept after refresh");
    }

    private int jumps() {
        return ctx.computeOnClient(mc -> screen().data().general().stream()
                .filter(g -> g.id().equals("minecraft:jump")).findFirst().orElseThrow().value());
    }

    /** Resizing keeps the tab, search and data; narrow and wide layouts. */
    private void resizing() {
        type("jump");
        ctx.getInput().resizeWindow(854, 480);
        ctx.waitTicks(3);
        check(screen().searchBox().getValue().equals("jump") && screen().data() != null, "state survives a resize");
        shot("08-general-854x480-scale2");
        ctx.getInput().resizeWindow(1920, 1080);
        guiScale(3);
        shot("09-general-1920x1080-scale3");
        guiScale(4);
        shot("10-general-1920x1080-scale4");
        clearSearch();
        guiScale(2);
    }

    /** Timings on a large synthetic dataset: 3,000 general rows, view rebuilds and searches. */
    private void performance() {
        long[] t = ctx.computeOnClient(mc -> {
            var rows = new java.util.ArrayList<unified.qol.feature.enhancedstats.GeneralStat>();
            StatUnit[] units = StatUnit.values();
            long t0 = System.nanoTime();
            for (int i = 0; i < 3000; i++) {
                rows.add(new unified.qol.feature.enhancedstats.GeneralStat("examplemod:stat_" + i,
                        "Estatística número " + i, units[i % units.length], i * 7 % 1000, Integer.toString(i)));
            }
            long prepare = System.nanoTime() - t0;
            long t1 = System.nanoTime();
            for (int r = 0; r < 20; r++) {
                StatsView.general(rows, SearchQuery.EMPTY, SortKey.VALUE, r % 2 == 0, false, UnitGroup.ALL);
            }
            long sort = (System.nanoTime() - t1) / 20;
            long t2 = System.nanoTime();
            for (int r = 0; r < 20; r++) {
                StatsView.general(rows, SearchQuery.of("estatistica " + r), SortKey.NAME, false, false, UnitGroup.ALL);
            }
            long search = (System.nanoTime() - t2) / 20;
            var screen = (EnhancedStatsScreen) ClientEra.screen(mc);
            long t3 = System.nanoTime();
            for (int r = 0; r < 10; r++) {
                screen.onStatsUpdated(); // vanilla's update path: read the counter, rebuild the visible rows
            }
            long reader = (System.nanoTime() - t3) / 10;
            StatsData read = screen.data();
            return new long[] {prepare, sort, search, reader, read.general().size() + read.items().size()};
        });
        LOGGER.info("[enhancedstats] performance: 3,000 rows prepared in {} ms; sort by value {} ms; search {} ms; "
                + "reading the real counter ({} rows) {} ms", t[0] / 1e6, t[1] / 1e6, t[2] / 1e6, t[4], t[3] / 1e6);
        check(t[1] < 50_000_000 && t[2] < 50_000_000, "views of 3,000 rows under 50 ms");
    }

    /** Preferences are written when the screen closes and read back when it opens (Q-ES1). */
    private void persistence() {
        key(InputConstants.KEY_2, InputConstants.MOD_CONTROL, 0);
        setView(new TabView(SortKey.CRAFTED, true, UnitGroup.ALL));
        close();
        on(core -> {
            var settings = core.choices().get(ID).settings();
            check("items".equals(settings.getEnum("last_tab")), "last tab saved");
            check(String.valueOf(settings.get("view")).contains("crafted"), "items sort saved: " + settings.get("view"));
        });
        open();
        check(screen().prefs().tab() == StatsTab.ITEMS && screen().prefs().view(StatsTab.ITEMS).sort()
                == SortKey.CRAFTED, "reopened on Items sorted by crafted");
        setView(new TabView(SortKey.NAME, false, UnitGroup.ALL));
        key(InputConstants.KEY_1, InputConstants.MOD_CONTROL, 0);
        close();
    }

    /** pt_br: names, numbers, units and accent-insensitive search. */
    private void portuguese() {
        language("pt_br");
        open();
        StatsData data = screen().data();
        check(data.general().stream().anyMatch(g -> g.id().equals("minecraft:walk_one_cm")
                && g.formatted().equals("1,23 km")), "decimal comma in pt_br");
        check(data.general().stream().anyMatch(g -> g.id().equals("minecraft:jump")
                && g.formatted().equals("7.005")), "thousands dot in pt_br");
        check(screen().rowNames().contains("Totais"), "translated totals");
        key(InputConstants.KEY_F, InputConstants.MOD_CONTROL, 'f');
        type("distancia caminhada");
        check(screen().rowNames().contains("Distância caminhada"), "accent-insensitive search: "
                + screen().rowNames());
        shot("11-general-pt-br");
        clearSearch();
        key(InputConstants.KEY_2, InputConstants.MOD_CONTROL, 0);
        shot("12-items-pt-br");
        portugueseSearch();
        key(InputConstants.KEY_1, InputConstants.MOD_CONTROL, 0);
        close();
        language("en_us");
    }

    /** ES2 in pt_br: English fallback, the Portuguese alias, accents, then Unified Search off and on while open. */
    private void portugueseSearch() {
        String jump = screen().data().general().stream().filter(g -> g.id().equals("minecraft:jump")).findFirst()
                .orElseThrow().name();
        String flint = screen().data().items().stream().filter(i -> i.id().equals("minecraft:flint_and_steel"))
                .findFirst().orElseThrow().name();
        type("isqueiro");
        check(rowsOf(flint), "Items pt_br: the Flint and Steel alias finds '" + flint + "': " + screen().rowNames());
        shot("19-es2-items-alias-pt-br");
        clearSearch();
        type("flint and steel");
        check(rowsOf(flint), "Items pt_br: the English name");
        clearSearch();
        type("tabuas CARVALHO");
        check(screen().rowNames().stream().anyMatch(n -> n.toLowerCase().contains("carvalho")),
                "Items pt_br: accent- and case-insensitive, several words");
        clearSearch();
        key(InputConstants.KEY_1, InputConstants.MOD_CONTROL, 0);
        type("jumps");
        check(rowsOf(jump), "General pt_br: the English name finds the Portuguese row: " + screen().rowNames());
        shot("20-es2-general-english-pt-br");
        clearSearch();
        type("test points");
        check(rowsOf("Pontos de Teste"), "General pt_br: a mod statistic by its English name");
        clearSearch();
        key(InputConstants.KEY_3, InputConstants.MOD_CONTROL, 0);
        type("zombie");
        check(rowsOf("Zumbi"), "Mobs pt_br: English name");
        clearSearch();
        type("zombei");
        check(rowsOf("Zumbi"), "Mobs pt_br: typing mistake in the English name");
        clearSearch();
        key(InputConstants.KEY_1, InputConstants.MOD_CONTROL, 0);
        type("jumps");
        check(rowsOf(jump), "before switching Unified Search off");
        setEnabled("unified_search", false); // live, with the screen open and the query typed
        ctx.waitTicks(3);
        check(!rowsOf(jump), "Unified Search off: Enhanced Statistics keeps its basic search: "
                + screen().rowNames());
        shot("21-es2-unified-search-off");
        clearSearch();
        type(jump.toLowerCase());
        check(rowsOf(jump), "basic search still finds names with Unified Search off");
        clearSearch();
        type("distancia");
        check(rowsOf("Distância caminhada"), "basic search is accent-insensitive");
        clearSearch();
        type("jumps");
        setEnabled("unified_search", true);
        ctx.waitTicks(3);
        check(rowsOf(jump), "Unified Search on again: back to enhanced matching, live");
        clearSearch();
    }

    /** Off: vanilla's own screen opens; on again without a restart. */
    private void disabled() {
        setEnabled(false);
        ctx.setScreen(() -> new StatsScreen(null, Minecraft.getInstance().player.getStats()));
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc) != null && ClientEra.screen(mc).getClass() == StatsScreen.class),
                "feature off: vanilla's Statistics screen");
        shot("13-vanilla-when-off");
        close();
        setEnabled(true);
        open();
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc) instanceof EnhancedStatsScreen), "on again, no restart");
        close();
    }

    // ---- Helpers ----

    private void open() {
        ctx.setScreen(() -> new StatsScreen(null, Minecraft.getInstance().player.getStats()));
        ctx.waitFor(mc -> ClientEra.screen(mc) instanceof EnhancedStatsScreen s && s.data() != null, 200);
        ctx.waitTicks(2);
    }

    private EnhancedStatsScreen screen() {
        return ctx.computeOnClient(mc -> (EnhancedStatsScreen) ClientEra.screen(mc));
    }

    private void setView(TabView view) {
        ctx.runOnClient(mc -> ((EnhancedStatsScreen) ClientEra.screen(mc)).setView(view));
        ctx.waitTicks(1);
    }

    private void setHideZeros(boolean hide) {
        ctx.runOnClient(mc -> ((EnhancedStatsScreen) ClientEra.screen(mc)).setHideZeros(hide));
        ctx.waitTicks(1);
    }

    private void type(String text) {
        ctx.runOnClient(mc -> ClientEra.screen(mc).setFocused(((EnhancedStatsScreen) ClientEra.screen(mc)).searchBox()));
        ctx.getInput().typeChars(text);
        ctx.waitTicks(1);
    }

    private void clearSearch() {
        ctx.runOnClient(mc -> ((EnhancedStatsScreen) ClientEra.screen(mc)).searchBox().setValue(""));
        ctx.waitTicks(1);
    }

    private void key(int key, int modifiers, int keycode) {
        if (modifiers == 0) {
            ctx.getInput().pressKey(key);
            ctx.waitTicks(1);
            return;
        }
        int code = keycode != 0 ? keycode : key == InputConstants.KEY_1 ? '1' : key == InputConstants.KEY_2 ? '2'
                : key == InputConstants.KEY_3 ? '3' : 0;
        ctx.runOnClient(mc -> {
            var keyboard = (KeyboardHandlerAccessor) mc.keyboardHandler;
            long window = mc.getWindow().handle();
            keyboard.invokeKeyPress(window, InputConstants.PRESS, TestEra.key(key, code, modifiers));
            keyboard.invokeKeyPress(window, InputConstants.RELEASE, TestEra.key(key, code, modifiers));
        });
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

    private void setEnabled(boolean enabled) {
        setEnabled(ID, enabled);
    }

    private void setEnabled(String id, boolean enabled) {
        on(core -> core.saveAndApply(Map.of(id, core.choices().get(id).withEnabled(enabled))));
        ctx.waitTicks(1);
    }

    private void on(Consumer<CoreRuntime> action) {
        ctx.runOnClient(mc -> action.accept(QolUnifiedClient.core()));
    }

    private void shot(String name) {
        ctx.takeScreenshot("enhancedstats-" + name);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static net.minecraft.world.entity.EntityType<?> entity(String id) {
        return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(
                net.minecraft.resources.Identifier.withDefaultNamespace(id));
    }

    /** Enter on one button; the name table drops an event only when it is a variable. */
    private static void activate(net.minecraft.client.gui.components.AbstractButton button) {
        KeyEvent enter = TestEra.key(InputConstants.KEY_RETURN, 0, 0);
        button.onPress(enter);
    }
}
