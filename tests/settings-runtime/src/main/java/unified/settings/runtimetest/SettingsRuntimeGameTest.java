package unified.settings.runtimetest;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.client.era.ClientEra;
import unified.qol.feature.inventorysearch.InventorySearchHolder;
import unified.test.acceptance.AcceptanceEvidence;
import unified.settings.config.WorkspacePreferences;
import unified.settings.registry.ModuleEntry;
import unified.settings.registry.ProviderRegistry;
import unified.settings.ui.SettingsEntry;
import unified.settings.ui.UnifiedSettingsScreen;
import unified.settings.ui.WorkspaceNavigation;
import unified.test.era.TestEra;

/**
 * Runtime checks of the Settings system with the real production client JAR (docs/architecture/unified-settings-integration.md
 * §19; R1): one unified_client and no legacy mod, one U key, one Options button at every GUI scale, module order,
 * navigation and return paths. Scenario {@code Client} (the consolidated JAR, QoL and Optimizations both inside); the
 * former QolOnly, OptimizationsOnly and Both scenarios of the separate mods no longer exist.
 */
public final class SettingsRuntimeGameTest implements FabricClientGameTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("unified_settings_runtime_test");
    private static final String QOL = "qol_unified";
    private static final String OPTIMIZATIONS = "unified_optimizations";
    private static final String SERVER = "unified_server";

    private ClientGameTestContext ctx;
    private boolean qol;
    private boolean optimizations;

    @Override
    public void runTest(ClientGameTestContext context) {
        ctx = AcceptanceEvidence.nested(context);
        AcceptanceEvidence.run(context, this::checkSettings);
    }

    private void checkSettings() {
        String scenario = System.getProperty("unified_settings.test.scenario", "?");
        qol = true;
        optimizations = true;
        ctx.waitForScreen(TitleScreen.class);
        loadedMods();
        if (System.getenv("UNIFIED_CONFIG_STEP") != null) {
            ctx.runOnClient(mc -> checkPortability());
            return;
        }
        keyMappings();
        legacyKeyMigration();
        optionsButtonAtEveryScale(scenario);
        navigation(scenario);
        if (scenario.equals("Modmenu") && !FabricLoader.getInstance().isModLoaded("modmenu")) {
            AcceptanceEvidence.blocked("pinned Mod Menu fixture did not load");
        }
        modMenu();
        keyInWorld();
        LOGGER.info("[settings-runtime] {} passed", scenario);
    }

    /** Use the running components, including their actual registration, instance paths and save logic. */
    private void checkPortability() {
        String mode = System.getenv("UNIFIED_CONFIG_STEP");
        boolean write = "write".equals(mode);
        boolean newer = "newer".equals(mode);
        boolean modern = System.getenv("UNIFIED_ACCEPTANCE_MC").equals(System.getenv("UNIFIED_CONFIG_PORT"));
        boolean previous = modern && !newer;
        var core = unified.qol.QolUnifiedClient.core();
        var zoom = core.choices().get("zoom");
        var prefs = WorkspacePreferences.shared();
        check(zoom.enabled() == previous && zoom.explicitEnabled(), "QoL explicit override loaded");
        check(unified.optimizations.core.Optimizations.isEnabled("fast_ip_ping") == previous, "ping override");
        check((previous ? "food_hud" : "zoom").equals(prefs.getLastFeature()), "workspace selection");
        check(core.configurationReadOnly() == newer, "schema guard");
        var save = core.saveAndApply(java.util.Map.of("zoom", zoom.withEnabled(write || newer ? !previous : previous)));
        check(save.save().name().equals(newer ? "READ_ONLY" : write ? "SAVED" : "NO_CHANGE"), "QoL save");
        if (!write && !newer) return;
        var error = unified.optimizations.core.Optimizations.setEnabled("fast_ip_ping", !previous);
        check((error != null) == newer, "Optimizations save");
        try {
            prefs.rememberFeature("qol_unified", previous ? "zoom" : "food_hud");
            check(!newer, "newer workspace must be read-only");
        } catch (IOException failure) {
            if (!newer) throw new UncheckedIOException(failure);
        }
    }

    /** Exactly one unified_client, of the built version, from the production JAR; no legacy Unified mod. */
    private void loadedMods() {
        ctx.runOnClient(mc -> {
            List<ModContainer> clients = FabricLoader.getInstance().getAllMods().stream()
                    .filter(m -> m.getMetadata().getId().equals("unified_client")).toList();
            check(clients.size() == 1, "one unified_client, found " + clients.size());
            String expected = System.getProperty("unified_client.test.version", "?");
            String actual = clients.getFirst().getMetadata().getVersion().getFriendlyString();
            check(actual.equals(expected), "client " + expected + ", was " + actual);
            check(clients.getFirst().getContainingMod().isEmpty(), "not nested in another mod");
            if (System.getProperty("unified.acceptance.case") != null) {
                var paths = clients.getFirst().getOrigin().getPaths();
                check(paths.size() == 1 && paths.getFirst().toString().endsWith(".jar"),
                        "production archive origin: " + paths);
                recordProductionJar(paths.getFirst());
            }
            for (String legacy : List.of(QOL, OPTIMIZATIONS, "unified_settings")) {
                check(!FabricLoader.getInstance().isModLoaded(legacy), "no legacy mod " + legacy);
            }
            log("client", actual);
        });
    }

    private static void recordProductionJar(Path jar) {
        Path evidence = Path.of(System.getenv("UNIFIED_ACCEPTANCE_PROFILE")).resolve("production-jar.txt");
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(jar));
            Files.writeString(evidence, HexFormat.of().formatHex(digest) + "  " + jar.getFileName() + "\n");
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        } catch (NoSuchAlgorithmException error) {
            throw new AssertionError(error);
        }
    }

    /** One shared key, default physical U; QoL's legacy key is gone (M2.1.2). */
    private void keyMappings() {
        ctx.runOnClient(mc -> {
            KeyMapping[] keys = mc.options.keyMappings;
            check(count(keys, SettingsEntry.KEY_OPEN) == 1, "one key.unified_settings.open");
            KeyMapping open = SettingsEntry.getOpenKey();
            check(open != null && open.getDefaultKey().getValue() == InputConstants.KEY_U, "default physical U");
            check(count(keys, "key.qol_unified.open_settings") == 0, "legacy QoL key no longer registered");
            long uDefaults = Arrays.stream(keys).filter(k -> k.getDefaultKey().getValue() == InputConstants.KEY_U)
                    .count();
            check(uDefaults == 1, "no other default U binding, found " + uDefaults);
        });
    }

    private static long count(KeyMapping[] keys, String name) {
        return Arrays.stream(keys).filter(k -> k.getName().equals(name)).count();
    }

    /** One button, overlapping nothing, at GUI scales 1–4 and two window sizes; also after resizes. */
    private void optionsButtonAtEveryScale(String scenario) {
        int[][] windows = {{854, 480}, {1920, 1080}};
        for (int[] window : windows) {
            ctx.getInput().resizeWindow(window[0], window[1]);
            for (int scale = 1; scale <= 4; scale++) {
                int s = scale;
                ctx.runOnClient(mc -> {
                    mc.options.guiScale().set(s);
                    mc.resizeGui();
                });
                ctx.waitTicks(1);
                if ((int) (double) ctx.computeOnClient(mc -> mc.getWindow().getGuiScale()) != s) {
                    continue;
                }
                openOptions();
                ctx.runOnClient(mc -> {
                    Screen screen = ClientEra.screen(mc);
                    List<AbstractWidget> widgets = Screens.getWidgets(screen);
                    List<AbstractWidget> ours = widgets.stream().filter(SettingsEntry::isOptionsButton)
                            .toList();
                    check(ours.size() == 1, "one Options button at scale " + s + ", found " + ours.size());
                    AbstractWidget button = ours.getFirst();
                    for (AbstractWidget other : widgets) {
                        if (other != button) {
                            check(!overlaps(button, other), "button overlaps " + other.getMessage().getString()
                                    + " at " + window[0] + "x" + window[1] + " scale " + s);
                        }
                    }
                    check(button.getX() >= 0 && button.getRight() <= screen.width && button.getY() >= 0
                            && button.getBottom() <= screen.height, "inside the screen");
                    // FR1.1: between the FOV/Online row and the grid, aligned with both columns.
                    AbstractWidget online = byKey(widgets, "options.online");
                    AbstractWidget skin = byKey(widgets, "options.skinCustomisation");
                    AbstractWidget sounds = byKey(widgets, "options.sounds");
                    check(button.getY() >= online.getBottom() && button.getBottom() <= skin.getY()
                            && button.getX() == skin.getX() && button.getRight() == sounds.getRight(),
                            "between the top row and the grid at " + window[0] + "x" + window[1] + " scale " + s);
                });
                ctx.takeScreenshot("settings-runtime-" + scenario + "-options-" + window[0] + "x" + window[1]
                        + "-gui" + s);
            }
        }
        ctx.getInput().resizeWindow(854, 480);
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(2);
            mc.resizeGui();
        });
        ctx.waitTicks(1);
    }

    /**
     * Library 1.2+: the workspace opens on Home unless the preferences ask for the last feature (integration §22). A
     * development run starts without a preferences file (Home); the packaged run (tests/packaged/settings.sh) starts
     * from an existing file that asks for QoL's zoom, which must be restored.
     */
    private static void checkOpening(UnifiedSettingsScreen screen) {
        var selection = WorkspacePreferences.shared().openingSelection();
        if (selection == null) {
            check(screen.navigation().isHome(), "opens on Home");
        } else {
            check(selection.featureId().equals(screen.navigation().selected()),
                    "opens the remembered feature " + selection + ", was " + screen.navigation().selected());
        }
        log("opened on", screen.navigation().isHome() ? "Home" : screen.navigation().selected());
    }

    private static boolean overlaps(AbstractWidget a, AbstractWidget b) {
        return a.getX() < b.getRight() && b.getX() < a.getRight() && a.getY() < b.getBottom()
                && b.getY() < a.getBottom();
    }

    /**
     * Options → Unified Settings opens the integrated workspace directly (M2.1.2): module rows only with both mods,
     * Optimizations listed without fake features, search across modules, Back returns to Options.
     */
    private void navigation(String scenario) {
        openOptions();
        click(SettingsEntry::isOptionsButton);
        ctx.waitForScreen(UnifiedSettingsScreen.class);
        ctx.waitTicks(2);
        ctx.runOnClient(mc -> {
            List<String> order = ProviderRegistry.modules().stream().map(ModuleEntry::modId).toList();
            List<String> expected = new ArrayList<>();
            if (qol) {
                expected.add(QOL);
            }
            if (optimizations) {
                expected.add(OPTIMIZATIONS);
            }
            expected.add(SERVER); // SC9.3: the Unified Server module, registered by the Fabric client after them
            check(order.equals(expected), "modules " + order + ", expected " + expected);
            check(ProviderRegistry.modules().stream().allMatch(ModuleEntry::available), "no failed provider");
            UnifiedSettingsScreen screen = (UnifiedSettingsScreen) ClientEra.screen(mc);
            List<WorkspaceNavigation.Row> rows = screen.navRows();
            // SC9.3: modules are tabs in registry order; the sidebar lists only the active module.
            List<String> tabs = screen.moduleTabs().stream().map(unified.settings.ui.ModuleTab::moduleId).toList();
            check(tabs.equals(expected), "module tabs " + tabs);
            check(rows.stream().noneMatch(r -> r.kind() == WorkspaceNavigation.Kind.MODULE), "no module rows");
            if (qol) {
                checkOpening(screen);
                check(screen.workspace(QOL) != null, "QoL workspace attached");
                check(rows.stream().anyMatch(r -> r.kind() == WorkspaceNavigation.Kind.CATEGORY),
                        "QoL categories shown");
            } else {
                checkOpening(screen);
                check(classMissing("unified.qol.ui.screen.QolWorkspace"), "no QoL classes");
            }
            if (optimizations) {
                List<String> features = screen.navigation().modules().stream()
                        .filter(m -> m.id().equals(OPTIMIZATIONS)).flatMap(m -> m.features().stream())
                        .map(f -> f.categoryId() + "/" + f.id()).toList();
                check(features.equals(List.of("network/fast_ip_ping", "performance/fast_quit")),
                        "Optimizations: only implemented features, " + features);
                check(rows.stream().noneMatch(r -> r.kind() == WorkspaceNavigation.Kind.NOTE), "no empty note");
            }
        });
        ctx.takeScreenshot("settings-runtime-" + scenario + "-workspace");
        if (qol && optimizations) {
            // SC9.3: the Optimizations tab shows its own categories only; then back to QoL.
            ctx.runOnClient(mc -> {
                UnifiedSettingsScreen screen = (UnifiedSettingsScreen) ClientEra.screen(mc);
                screen.selectModule(OPTIMIZATIONS);
                check(screen.navRows().stream().filter(r -> r.kind() == WorkspaceNavigation.Kind.CATEGORY)
                        .allMatch(r -> r.moduleId().equals(OPTIMIZATIONS)) && screen.navRows().stream()
                        .anyMatch(r -> r.kind() == WorkspaceNavigation.Kind.CATEGORY), "Optimizations categories only");
            });
            ctx.waitTicks(1);
            ctx.takeScreenshot("settings-runtime-" + scenario + "-groups");
            ctx.runOnClient(mc -> {
                UnifiedSettingsScreen screen = (UnifiedSettingsScreen) ClientEra.screen(mc);
                screen.selectModule(QOL);
                screen.selectHome(); // as before: the layout checks below start on Home
            });
        }
        // Narrow GUI (drawer below 400 GUI px) and an ultrawide window (workspace centered and bounded).
        layout(scenario, 640, 480, 2, "narrow");
        layout(scenario, 2560, 1080, 2, "ultrawide");
        layout(scenario, 854, 480, 2, null);
        if (qol) {
            // Search spans the modules and lists results under their owning module.
            ctx.runOnClient(mc -> {
                Screen screen = ClientEra.screen(mc);
                var box = (net.minecraft.client.gui.components.EditBox) screen.children().stream()
                        .filter(net.minecraft.client.gui.components.EditBox.class::isInstance).findFirst()
                        .orElseThrow();
                screen.setFocused(box);
                box.setValue("zoom");
            });
            ctx.waitTicks(2);
            ctx.runOnClient(mc -> {
                UnifiedSettingsScreen screen = (UnifiedSettingsScreen) ClientEra.screen(mc);
                check("zoom".equals(screen.navigation().selected()), "search selects the first match");
                List<WorkspaceNavigation.Row> rows = screen.navRows();
                check(rows.stream().anyMatch(r -> r.kind() == WorkspaceNavigation.Kind.FEATURE
                        && "zoom".equals(r.featureId()) && r.moduleId().equals(QOL)), "Zoom found under QoL");
                check(rows.stream().noneMatch(r -> r.moduleId().equals(OPTIMIZATIONS)),
                        "modules without matches are hidden");
            });
            ctx.takeScreenshot("settings-runtime-" + scenario + "-search");
        }
        ctx.runOnClient(mc -> ClientEra.screen(mc).onClose()); // Back
        ctx.waitTicks(2);
        ctx.runOnClient(mc -> check(ClientEra.screen(mc) instanceof OptionsScreen, "back to Options"));
        ctx.setScreen(TitleScreen::new);
        ctx.waitTicks(2);
    }

    /**
     * The run directory is seeded with options.txt binding QoL's former key to K (build.gradle.kts). With QoL it moves
     * to the shared key once, through Minecraft's own options save, and the legacy line is gone afterwards; without
     * QoL nothing moves.
     */
    private void legacyKeyMigration() {
        // The game-test harness restores default options in memory before the test starts, so the migrated binding is
        // checked where Minecraft saved it at client start.
        ctx.runOnClient(mc -> {
            try {
                List<String> lines = java.nio.file.Files.readAllLines(mc.gameDirectory.toPath().resolve("options.txt"));
                String shared = lines.stream().filter(l -> l.startsWith("key_key.unified_settings.open:")).findFirst()
                        .orElse("-");
                check(shared.equals("key_key.unified_settings.open:key.keyboard." + (qol ? "k" : "u")),
                        "saved shared key: " + shared);
                check(lines.stream().noneMatch(l -> l.startsWith("key_key.qol_unified.open_settings:")),
                        "legacy line dropped by Minecraft's save, so the migration runs once");
                log("saved shared key", shared);
            } catch (java.io.IOException e) {
                throw new AssertionError(e);
            }
        });
    }

    private void layout(String scenario, int w, int h, int scale, String shot) {
        ctx.getInput().resizeWindow(w, h);
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(scale);
            mc.resizeGui();
        });
        ctx.waitTicks(2);
        if (shot != null) {
            ctx.runOnClient(mc -> check(ClientEra.screen(mc) instanceof UnifiedSettingsScreen, "workspace after resize"));
            ctx.takeScreenshot("settings-runtime-" + scenario + "-" + shot);
        }
    }

    private static boolean classMissing(String name) {
        try {
            Class.forName(name);
            return false;
        } catch (ClassNotFoundException e) {
            return true;
        }
    }

    /** The shared key, as bound now, opens Unified Settings in game; Escape returns to the game. */
    private void keyInWorld() {
        // The harness restores default bindings without rebuilding Minecraft's key lookup; rebuild it as a rebind would.
        int key = ctx.computeOnClient(mc -> {
            KeyMapping.resetMapping();
            log("in-memory shared key", SettingsEntry.getOpenKey().saveString());
            return InputConstants.getKey(SettingsEntry.getOpenKey().saveString()).getValue();
        });
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            TestEra.waitForChunks(world);
            ctx.getInput().pressKey(ClientEra.KEYBOARD.getOrCreate(key));
            ctx.waitForScreen(UnifiedSettingsScreen.class);
            ctx.getInput().pressKey(ClientEra.KEYBOARD.getOrCreate(InputConstants.KEY_ESCAPE));
            ctx.waitTicks(2);
            ctx.runOnClient(mc -> check(ClientEra.screen(mc) == null, "Escape returns to the game"));
            unifiedSearch(world);
            effectHud(world);
            armorHudAndTooltip(world);
        }
    }

    /**
     * Unified Search from the production JAR (unified-search-v1.md §16, US2): its Mixins and feature are active in a
     * packaged install; then Inventory Search's tag query (US2.1). In English, the creative search's typo "elyrta" finds nothing in vanilla; Unified's fuzzy
     * fallback finds the Elytra. The search tab is opened with the chat key, as a player does.
     */
    private void unifiedSearch(TestSingleplayerContext world) {
        world.getServer().runCommand("gamemode creative @a");
        ctx.waitTicks(5);
        ctx.setScreen(() -> {
            Minecraft mc = Minecraft.getInstance();
            return new CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), false);
        });
        ctx.waitForScreen(CreativeModeInventoryScreen.class);
        ctx.getInput().pressKey(options -> options.keyChat);
        // A key press ends the screen's ignoreTextInput (set by the chat key), as the next real keystroke would.
        ctx.getInput().pressKey(ClientEra.KEYBOARD.getOrCreate(InputConstants.KEY_END));
        ctx.getInput().typeChars("elyrta");
        ctx.waitTicks(2);
        boolean found = ctx.computeOnClient(mc -> ((CreativeModeInventoryScreen) ClientEra.screen(mc)).getMenu().items
                .stream().anyMatch(stack -> stack.is(Items.ELYTRA)));
        check(found, "Unified Search: 'elyrta' finds the Elytra in the packaged client");
        log("unified search", "elyrta -> elytra");
        ctx.getInput().pressKey(ClientEra.KEYBOARD.getOrCreate(InputConstants.KEY_ESCAPE));
        ctx.waitTicks(2);
        // Inventory Search (US2.1): a tag query marks the log in the survival inventory; US2.2: and a shulker box
        // holding a bundle holding a birch log, at depth 2.
        world.getServer().runCommand("gamemode survival @a");
        world.getServer().runCommand("clear @a");
        world.getServer().runCommand("item replace entity @a inventory.0 with oak_log");
        world.getServer().runCommand("item replace entity @a inventory.1 with oak_planks");
        world.getServer().runCommand("item replace entity @a inventory.2 with shulker_box[container=[{slot:0,item:"
                + "{id:\"minecraft:bundle\",count:1,components:{\"minecraft:bundle_contents\":[{id:\"minecraft:birch_log\","
                + "count:1}]}}}]]");
        ctx.waitTicks(5);
        ctx.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
        ctx.waitForScreen(InventoryScreen.class);
        ctx.waitTicks(2);
        // Click the field, as a player would, then type.
        double[] at = ctx.computeOnClient(mc -> {
            var field = ((InventorySearchHolder) ClientEra.screen(mc)).qolUnified$searchSession().fieldWidget();
            double scale = mc.getWindow().getGuiScale();
            return new double[] {(field.getX() + 10) * scale, (field.getY() + 6) * scale};
        });
        ctx.getInput().setCursorPos(at[0], at[1]);
        ctx.waitTicks(1);
        ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTicks(1);
        ctx.getInput().typeChars("#minecraft:logs");
        ctx.waitTicks(3);
        String state = ctx.computeOnClient(mc -> {
            var session = ((InventorySearchHolder) ClientEra.screen(mc)).qolUnified$searchSession();
            var m = session.matches();
            return "text '" + session.text() + "', focused " + session.focused() + ", count "
                    + (m == null ? "none" : m.count() + ", slot 9 " + m.isMatch(9) + ", slot 11 depth "
                    + m.nestedDepth(11));
        });
        var matches = ctx.computeOnClient(mc -> ((InventorySearchHolder) ClientEra.screen(mc)).qolUnified$searchSession()
                .matches());
        check(matches != null && matches.count() == 2 && matches.isDirect(9) && !matches.isMatch(10)
                && !matches.isDirect(11) && matches.nestedDepth(11) == 2,
                "Inventory Search: #minecraft:logs marks the oak log and the box at depth 2 only; " + state);
        log("inventory search", "#minecraft:logs -> oak log (direct), shulker box (depth 2)");
        ctx.getInput().pressKey(ClientEra.KEYBOARD.getOrCreate(InputConstants.KEY_ESCAPE));
        ctx.getInput().pressKey(ClientEra.KEYBOARD.getOrCreate(InputConstants.KEY_ESCAPE));
        ctx.waitTicks(2);
    }

    /**
     * Effect HUD from the production JAR (effect-hud-v1.md §9, EH1): its Mixin decorates vanilla's effect panel with
     * the level, amplifier 255 as CCLVI, and a full duration bar.
     */
    private void effectHud(TestSingleplayerContext world) {
        world.getServer().runCommand("effect give @a luck 30 255");
        ctx.waitTicks(5);
        ctx.runOnClient(mc -> unified.qol.feature.effecthud.EffectHudRenderer.resetDrawn());
        ctx.waitTicks(3);
        var drawn = ctx.computeOnClient(mc -> unified.qol.feature.effecthud.EffectHudRenderer.drawn()
                .get(net.minecraft.world.effect.MobEffects.LUCK));
        check(drawn != null && "CCLVI".equals(drawn.label()) && drawn.lit() == 18 && !drawn.warning(),
                "Effect HUD: Luck 255 drawn as CCLVI with a full bar and no warning for 30 seconds; " + drawn);
        log("effect hud", "luck 255 -> CCLVI, full bar");
        world.getServer().runCommand("effect clear @a");
        ctx.waitTicks(2);
    }

    /**
     * FR1 from the production JAR: Armor HUD's Mixin draws the strip once armor is worn (armor-hud-v1.md §7), and
     * Enhanced Item Tooltip's two Mixins add the durability line and level/maximum (enhanced-item-tooltip-v1.md §7).
     */
    private void armorHudAndTooltip(TestSingleplayerContext world) {
        world.getServer().runCommand("gamemode survival @a");
        world.getServer().runCommand("item replace entity @a armor.head with iron_helmet[damage=10]");
        world.getServer().runCommand("item replace entity @a hotbar.0 with diamond_pickaxe[enchantments={unbreaking:3,"
                + "efficiency:4,mending:1}]");
        ctx.waitTicks(5);
        long before = ctx.computeOnClient(mc -> unified.qol.feature.armorhud.ArmorHudRenderer.drawn());
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> unified.qol.feature.armorhud.ArmorHudRenderer.drawn()) > before,
                "Armor HUD: the strip is drawn with a helmet worn");
        log("armor hud", "strip drawn with a helmet");
        List<String> lines = ctx.computeOnClient(mc -> mc.player.getInventory().getItem(0)
                .getTooltipLines(net.minecraft.world.item.Item.TooltipContext.of(mc.level), mc.player,
                        net.minecraft.world.item.TooltipFlag.NORMAL)
                .stream().map(net.minecraft.network.chat.Component::getString).toList());
        check(lines.containsAll(List.of("Unbreaking III/III", "Efficiency IV/V", "Mending I/I",
                "Durability: 1561 / 1561")), "Enhanced Item Tooltip lines: " + lines);
        log("item tooltip", "Unbreaking III/III, Efficiency IV/V, Mending I/I, Durability: 1561 / 1561");
        world.getServer().runCommand("clear @a");
        ctx.waitTicks(2);
    }

    /**
     * FR1.1: with Mod Menu installed (scenario with-modmenu of tests/packaged/settings.sh), Mod Menu finds Unified's
     * modmenu entry point and its config screen is the Unified workspace, whose Back returns to the screen Mod Menu
     * passed. Without Mod Menu nothing is checked here (the packaged script asserts it was not loaded). Mod Menu is
     * reached by name, so this test mod needs no Mod Menu dependency.
     */
    private void modMenu() {
        if (!FabricLoader.getInstance().isModLoaded("modmenu")) {
            log("Mod Menu", "absent");
            return;
        }
        var ours = FabricLoader.getInstance().getEntrypointContainers("modmenu", Object.class).stream()
                .filter(c -> c.getProvider().getMetadata().getId().equals("unified_client")).toList();
        check(ours.size() == 1 && ours.getFirst().getEntrypoint().getClass().getName()
                .equals("unified.client.fabric.UnifiedModMenu"), "one Unified modmenu entry point");
        Screen parent = ctx.computeOnClient(mc -> new TitleScreen());
        ctx.setScreen(() -> {
            try {
                return (Screen) Class.forName("com.terraformersmc.modmenu.ModMenu")
                        .getMethod("getConfigScreen", String.class, Screen.class).invoke(null, "unified_client", parent);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        ctx.waitForScreen(UnifiedSettingsScreen.class);
        ctx.waitTicks(1);
        ctx.takeScreenshot("settings-runtime-modmenu-config-screen");
        click(w -> key(w).equals("unified_settings.back"));
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc)) == parent, "Back returns to Mod Menu's parent screen");
        log("Mod Menu", "config screen opens Unified Settings");
    }

    private static AbstractWidget byKey(List<AbstractWidget> widgets, String key) {
        return widgets.stream().filter(w -> key(w).equals(key)).findFirst()
                .orElseThrow(() -> new AssertionError("no widget " + key));
    }

    private void openOptions() {
        ctx.setScreen(() -> TestEra.options(new TitleScreen()));
        ctx.waitForScreen(OptionsScreen.class);
        ctx.waitTicks(1);
    }

    private void click(Predicate<AbstractWidget> which) {
        double[] center = ctx.computeOnClient(mc -> {
            AbstractWidget w = Screens.getWidgets(ClientEra.screen(mc)).stream().filter(which).findFirst()
                    .orElseThrow(() -> new AssertionError("widget not found"));
            double scale = mc.getWindow().getGuiScale();
            return new double[] {(w.getX() + w.getWidth() / 2.0) * scale, (w.getY() + w.getHeight() / 2.0) * scale};
        });
        ctx.getInput().setCursorPos(center[0], center[1]);
        ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTicks(1);
    }

    private static String key(AbstractWidget widget) {
        return widget.getMessage().getContents() instanceof TranslatableContents t ? t.getKey() : "";
    }

    private static void log(String what, Object value) {
        LOGGER.info("[settings-runtime] {}: {}", what, value);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
