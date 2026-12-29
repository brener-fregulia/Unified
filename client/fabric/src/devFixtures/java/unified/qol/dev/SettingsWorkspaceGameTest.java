package unified.qol.dev;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.contents.TranslatableContents;
import unified.client.ClientUpdates;
import unified.client.era.ClientEra;
import unified.qol.QolUnifiedClient;
import unified.qol.core.FeatureCategory;
import unified.qol.core.era.EraWidgets;
import unified.qol.feature.keyboardmap.KeyboardMapScreen;
import unified.qol.feature.keyboardmap.KeyboardMapTexts;
import unified.qol.ui.FeatureComparisons;
import unified.qol.ui.UiKeys;
import unified.qol.ui.screen.FeatureSwitch;
import unified.qol.ui.screen.QolWorkspace;
import unified.settings.api.ExperimentalFeatures;
import unified.settings.config.OpeningBehavior;
import unified.settings.config.WorkspacePreferences;
import unified.settings.transfer.ConfigTransfers;
import unified.settings.ui.ConfigTransferScreen;
import unified.settings.ui.ModuleTab;
import unified.settings.ui.UnifiedSettingsScreen;
import unified.settings.ui.WorkspaceKeys;
import unified.test.era.TestEra;

/**
 * Development-only client game test for the unified settings workspace (settings-ux-v1.md), in the disposable
 * {@code build/run-gametest-settings} directory. Drives the real screen with the simulated mouse; keyboard handling is
 * exercised through the widgets' own key handlers, because simulated keys do not reach every screen here.
 */
final class SettingsWorkspaceGameTest {
    private static final String[] FEATURES = {"food_hud", "target_info", "shulker_preview", "keyboard_map",
        "chat_heads", "sound_control"};

    private final ClientGameTestContext ctx;

    SettingsWorkspaceGameTest(ClientGameTestContext ctx) {
        this.ctx = ctx;
    }

    void run() {
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(2);
            mc.resizeGui();
        });
        home();
        documentation();
        updates();
        experimentalGate();
        navigation();
        moduleNavigation();
        switchAutoApply();
        saveFailure();
        keyboard();
        search();
        tools();
        commit();
        sizes();
        optionsButton();
        sidebarPersistence();
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            TestEra.waitForChunks(world);
            world.getServer().runCommand("gamemode survival @a");
            comparisonsInWorld();
            foodHudOffInWorld();
        }
        ctx.setScreen(TitleScreen::new);
        sidebarForRestart();
        // Left ON for the second launch, which checks it is read before Inventory Tabs starts.
        ctx.runOnClient(mc -> setGate(true));
        importAndExport();
    }

    /** Second launch (scenario "settingsrestart"): the Food HUD switched OFF in the previous run is still OFF. */
    void afterRestart() {
        check(!QolUnifiedClient.core().choices().get("food_hud").enabled(), "Food HUD OFF survived the restart");
        check(QolUnifiedClient.core().lifecycle().state("food_hud").name().equals("INACTIVE"), "and is inactive");
        importAfterRestart();
        open();
        check(home(true), "opens on Home after a restart (home mode)");
        // The module selector (§31) opens on QoL; its category expansion survived the restart (§29.3).
        check("qol_unified".equals(activeModule()), "QoL active after restart");
        for (FeatureCategory category : FeatureCategory.values()) {
            boolean open = category == FeatureCategory.AUDIO || category == FeatureCategory.CONTROLS;
            check(expanded(category) == open, category + " expansion after restart");
        }
        shot("29-sidebar-after-restart");
        selectFeature("food_hud");
        check(locate(UiKeys.SWITCH_OFF).isPresent(), "the switch shows OFF after restart");
        shot("30-after-restart");
        click(UiKeys.SWITCH_OFF);
        check(QolUnifiedClient.core().choices().get("food_hud").enabled(), "re-enabled for later runs");
        back();
        // The experimental gate set ON in the previous run was read before Inventory Tabs started.
        check(ExperimentalFeatures.enabled(), "experimental gate ON survived the restart");
        check(QolUnifiedClient.core().lifecycle().state("inventory_tabs").name().equals("ACTIVE"),
                "Inventory Tabs started with the gate ON");
        ctx.runOnClient(mc -> setGate(false));
        check(QolUnifiedClient.core().lifecycle().state("inventory_tabs").name().equals("INACTIVE"),
                "and stopped at once when it was turned OFF");
    }

    // ---- In a world: Food HUD OFF removes the HUD at once, and reopening shows OFF ----

    private void foodHudOffInWorld() {
        ctx.setScreen(() -> null);
        ctx.waitTicks(5);
        long before = ctx.computeOnClient(mc ->
                unified.qol.feature.foodhud.FoodHudRenderer.foodOverlayFrames());
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> unified.qol.feature.foodhud.FoodHudRenderer
                .foodOverlayFrames()) > before, "Food HUD draws while ON");
        open();
        selectFeature("food_hud");
        click(UiKeys.SWITCH_ON);
        check(QolUnifiedClient.core().lifecycle().state("food_hud").name().equals("INACTIVE"),
                "Food HUD OFF applied without Done");
        check(config().contains("food_hud"), "and saved");
        back();
        ctx.waitTicks(5);
        long off = ctx.computeOnClient(mc ->
                unified.qol.feature.foodhud.FoodHudRenderer.foodOverlayFrames());
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> unified.qol.feature.foodhud.FoodHudRenderer
                .foodOverlayFrames()) == off, "the HUD overlay is gone");
        shot("23-food-hud-off-in-world");
        open();
        selectFeature("food_hud");
        check(locate(UiKeys.SWITCH_OFF).isPresent(), "reopened: still OFF");
        back();
        // Left OFF on purpose: the "settingsrestart" scenario checks it after a real restart.
    }

    // ---- Persistence failure: nothing applied, Retry and Undo ----

    private void saveFailure() {
        Path blocker = configFile().resolveSibling("config.json.tmp");
        open();
        selectFeature("chat_heads");
        block(blocker, true); // the atomic write's temporary file cannot be created
        byte[] before = configBytes();
        click(UiKeys.SWITCH_ON);
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> QolWorkspace.of(ClientEra.screen(mc)).orElseThrow().saveFailedNow()), "failure reported");
        check(QolUnifiedClient.core().lifecycle().state("chat_heads").name().equals("ACTIVE"),
                "nothing applied after a failed save");
        check(java.util.Arrays.equals(before, configBytes()), "file untouched");
        shot("09-save-failed");
        click(WorkspaceKeys.RETRY_SAVE);
        check(ctx.computeOnClient(mc -> QolWorkspace.of(ClientEra.screen(mc)).orElseThrow().saveFailedNow()), "retry fails while blocked");
        block(blocker, false);
        click(WorkspaceKeys.RETRY_SAVE);
        check(!ctx.computeOnClient(mc -> QolWorkspace.of(ClientEra.screen(mc)).orElseThrow().saveFailedNow())
                && QolUnifiedClient.core().lifecycle().state("chat_heads").name().equals("INACTIVE"),
                "retry saves, then applies");
        // Undo: a failed change is dropped and the controls show what is stored.
        block(blocker, true);
        click(UiKeys.SWITCH_OFF);
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> QolWorkspace.of(ClientEra.screen(mc)).orElseThrow().saveFailedNow()), "second failure");
        click(WorkspaceKeys.UNDO_CHANGE);
        check(locate(UiKeys.SWITCH_OFF).isPresent() && !QolUnifiedClient.core().choices().get("chat_heads").enabled(),
                "undo shows the stored OFF");
        block(blocker, false);
        click(UiKeys.SWITCH_OFF);
        check(QolUnifiedClient.core().lifecycle().state("chat_heads").name().equals("ACTIVE"), "back ON");
        back();
    }

    private static void block(Path path, boolean blocked) {
        try {
            // A non-empty directory where the temporary file goes: it can be neither created nor deleted.
            Path inside = path.resolve("keep");
            if (blocked) {
                Files.createDirectories(path);
                Files.writeString(inside, "x");
            } else {
                Files.deleteIfExists(inside);
                Files.deleteIfExists(path);
            }
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    // ---- Navigation: every feature, inline settings, no second screen ----

    private void navigation() {
        open();
        check(home(true), "opens on Home, not on the first feature");
        selectFeature("food_hud");
        check("food_hud".equals(selected()), "food_hud selected");
        shot("01-food-hud");
        for (String id : FEATURES) {
            selectFeature(id);
            check(selected().equals(id), "selected " + id);
            check(ctx.computeOnClient(mc -> ClientEra.screen(mc) instanceof UnifiedSettingsScreen), "still one screen: " + id);
            shot("02-" + id);
        }
        // Descriptor types on real features: booleans and an enum (Food HUD), a map summary (Sound Control).
        selectFeature("food_hud");
        check(locate("options.on").isPresent(), "boolean rows inline: " + ctx.computeOnClient(mc -> {
            var all = new ArrayList<String>();
            visit(ClientEra.screen(mc), w -> all.add(w.getClass().getSimpleName() + ":" + w.getMessage().getContents()
                    + "@" + w.getY() + (EraWidgets.visible(w) ? "" : "(hidden)") + (w.isActive() ? "" : "(off)")));
            return all;
        }));
        check(locate(UiKeys.enumValue("food_hud", "tooltip", "always")).isPresent(), "enum row inline");
        selectFeature("sound_control");
        check(ctx.computeOnClient(mc -> textOnScreen(mc, UiKeys.MAP_ENTRIES)), "map summary row");
        // US2.2: the Search category holds both search features; Inventory keeps the other inventory features.
        Map<String, List<String>> byCategory = ctx.computeOnClient(mc -> screen(mc).navigation().modules().stream()
                .flatMap(m -> m.features().stream())
                .collect(java.util.stream.Collectors.groupingBy(f -> f.categoryId(), java.util.LinkedHashMap::new,
                        java.util.stream.Collectors.mapping(f -> f.id(), java.util.stream.Collectors.toList()))));
        check(byCategory.get("search").equals(List.of("inventory_search", "unified_search")),
                "Search category: " + byCategory.get("search"));
        check(byCategory.get("inventory").containsAll(List.of("shulker_preview", "mouse_tweaks", "inventory_tabs"))
                && byCategory.get("inventory").stream().noneMatch(id -> id.endsWith("_search")),
                "Inventory category: " + byCategory.get("inventory"));
        List<String> order = List.copyOf(byCategory.keySet());
        check(order.indexOf("search") == order.indexOf("inventory") + 1, "Search follows Inventory: " + order);
        selectFeature("inventory_search");
        check(expanded(FeatureCategory.SEARCH), "Search category expanded for Inventory Search");
        shot("02b-search-category");
        selectFeature("sound_control"); // the next step collapses Audio with Sound Control selected
        // Collapsing keeps the selection; contextual entry points preselect.
        click(UiKeys.category(FeatureCategory.AUDIO));
        check(selected().equals("sound_control") && !expanded(FeatureCategory.AUDIO), "collapse keeps selection");
        back();
        ctx.setScreen(() -> QolWorkspace.open(new TitleScreen(), "shulker_preview"));
        ctx.waitForScreen(UnifiedSettingsScreen.class);
        check(selected().equals("shulker_preview"), "contextual entry point preselects (Q-SU8)");
        back();
    }

    // ---- Home and the opening behavior (unified-settings-integration.md §22) ----

    private void home() {
        byte[] qolBefore = configBytes();
        // A fresh install: no shared preferences yet (this runs before the workspace first loads them).
        try {
            Files.deleteIfExists(prefsFile());
            // QoL read the file at startup for its experimental gate; a fresh install starts from nothing.
            WorkspacePreferences.reload();
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        open();
        check(home(true), "Home by default");
        // No saved expansion yet (an existing file without it behaves the same): categories closed. The module
        // selector (§31) lists every registered module in registry order, QoL active.
        check(tabs().equals(List.of("qol_unified", "unified_optimizations", "unified_server")), "tabs " + tabs());
        check("qol_unified".equals(activeModule()), "QoL active on Home");
        for (FeatureCategory category : FeatureCategory.values()) {
            check(!expanded(category), category + " starts collapsed");
        }
        check(ctx.computeOnClient(mc -> screen(mc).preferences().getOpeningBehavior() == OpeningBehavior.HOME),
                "default preference: home");
        check(locate(WorkspaceKeys.HOME_OPEN).isPresent(), "an Open button for QoL");
        check(locate(WorkspaceKeys.OPENING_HOME).isPresent(), "the opening preference shows Home");
        shot("00-home");
        // Open goes to the module's first feature; the Home row goes back.
        click(WorkspaceKeys.HOME_OPEN);
        check("food_hud".equals(selected()), "Open selects QoL's first feature");
        click(WorkspaceKeys.HOME);
        check(home(true), "the Home row returns to Home");
        // Home stays reachable while searching, and keeps the query.
        type("sound");
        check(home(false), "a search shows its first match");
        click(WorkspaceKeys.HOME);
        check(home(true) && ctx.computeOnClient(mc -> screen(mc).navigation().query()).equals("sound"),
                "Home during a search keeps the query");
        type("");
        selectFeature("sound_control");
        back();
        open();
        check(home(true), "home mode ignores the last feature");
        // Switch to "last feature": saved at once, the panel stays on Home.
        scrollHomeToEnd();
        click(WorkspaceKeys.OPENING_HOME);
        check(home(true), "changing the preference does not navigate");
        check(Files.exists(prefsFile()) && prefs().contains("\"opening_behavior\": \"last_feature\"")
                && prefs().contains("\"last_feature\": \"sound_control\""), "saved by id: " + prefs());
        check(!prefs().contains("food_hud\": {"), "no module settings in the shared file");
        back();
        open();
        check("sound_control".equals(selected()) && "qol_unified".equals(
                ctx.computeOnClient(mc -> screen(mc).navigation().selectedModule())), "last feature restored");
        check(expanded(FeatureCategory.AUDIO), "its category is expanded");
        shot("00-last-feature-restored");
        back();
        // A remembered feature that no longer exists, or a module that is gone, falls back to Home.
        ctx.runOnClient(mc -> {
            try {
                OpeningBehaviorAccess.remember("qol_unified", "removed_feature");
            } catch (IOException e) {
                throw new AssertionError(e);
            }
        });
        open();
        check(home(true), "missing feature: Home");
        back();
        ctx.runOnClient(mc -> {
            try {
                OpeningBehaviorAccess.remember("unified_graphics", "shaders");
            } catch (IOException e) {
                throw new AssertionError(e);
            }
        });
        open();
        check(home(true), "missing module: Home");
        // A contextual entry point still wins over the preference.
        back();
        ctx.setScreen(() -> QolWorkspace.open(new TitleScreen(), "shulker_preview"));
        ctx.waitForScreen(UnifiedSettingsScreen.class);
        ctx.waitTicks(2);
        check("shulker_preview".equals(selected()), "contextual entry wins");
        click(WorkspaceKeys.HOME);
        scrollHomeToEnd();
        click(WorkspaceKeys.OPENING_LAST);
        check(home(true), "back to home mode without navigating");
        check(prefs().contains("\"opening_behavior\": \"home\""), "home saved");
        back();
        open();
        check(home(true), "home mode again");
        back();
        check(java.util.Arrays.equals(qolBefore, configBytes()), "Home and its preference never touch QoL's config");
        // Portuguese.
        language("pt_br");
        open();
        check(home(true) && locate(WorkspaceKeys.HOME).isPresent(), "Home in pt_br");
        check(ctx.computeOnClient(mc -> net.minecraft.locale.Language.getInstance().getOrDefault(WorkspaceKeys.HOME)
                .equals("Início")), "translated Home row");
        shot("00-home-pt-br");
        back();
        language("en_us");
    }

    // ---- RM2: documentation links, opened only through vanilla's link confirmation ----

    private void documentation() {
        open();
        check(home(true), "documentation: starts on Home");
        // Home has no feature page: only Back in the footer, and the global Changelog entry.
        check(locate(WorkspaceKeys.DOCS_FEATURE).isEmpty(), "no feature documentation button on Home");
        scrollHomeTo(WorkspaceKeys.CHANGELOG);
        click(WorkspaceKeys.CHANGELOG);
        check(confirmedLink().equals("https://brener-fregulia.github.io/Unified/en-US/changelog/"),
                "Changelog asks to open the English changelog");
        shot("31-changelog-confirm");
        dismissConfirmation();
        check(home(true), "cancelling returns to Home");
        // A documented feature: the button opens its page; cancelling keeps the selection.
        selectFeature("target_info");
        shot("32-feature-documentation");
        click(WorkspaceKeys.DOCS_FEATURE);
        check(confirmedLink().equals("https://brener-fregulia.github.io/Unified/en-US/features/target_info/"),
                "Target Info documentation route");
        dismissConfirmation();
        check("target_info".equals(selected()), "the feature stays selected after cancelling");
        // Keyboard: the button reacts to Enter like any vanilla button.
        ctx.runOnClient(mc -> visit(ClientEra.screen(mc), w -> {
            if (w.getMessage().getContents() instanceof TranslatableContents t
                    && t.getKey().equals(WorkspaceKeys.DOCS_FEATURE)) {
                ClientEra.screen(mc).setFocused(w);
                pressKey(w, InputConstants.KEY_RETURN);
            }
        }));
        ctx.waitTicks(2);
        check(confirmedLink().endsWith("/en-US/features/target_info/"), "Enter opens the same confirmation");
        dismissConfirmation();
        // A feature the website does not document (a development sample) gets no button. A packaged Production client
        // has no sample at all: there every feature a player can open must have its button.
        boolean packaged = "packaged".equals(System.getProperty("unified.test.instance"));
        check(QolUnifiedClient.core().registry().find("dev_live_toggle").isPresent() != packaged,
                "the development samples exist in development only (packaged: " + packaged + ")");
        if (packaged) {
            for (unified.qol.core.Feature feature : QolUnifiedClient.core().registry().features()) {
                String id = feature.descriptor().id();
                selectFeature(id);
                check(id.equals(selected()) && locate(WorkspaceKeys.DOCS_FEATURE).isPresent(),
                        "documentation button for " + id + ", selected " + selected());
            }
        } else {
            selectFeature("dev_live_toggle");
            check(locate(WorkspaceKeys.DOCS_FEATURE).isEmpty() && locate(WorkspaceKeys.BACK).isPresent(),
                    "no documentation button for an undocumented feature");
        }
        back();
        // Portuguese maps to pt-BR.
        language("pt_br");
        open();
        selectFeature("food_hud");
        click(WorkspaceKeys.DOCS_FEATURE);
        check(confirmedLink().equals("https://brener-fregulia.github.io/Unified/pt-BR/features/food_hud/"),
                "pt_br uses the pt-BR route");
        shot("33-documentation-confirm-pt-br");
        dismissConfirmation();
        click(WorkspaceKeys.HOME);
        scrollHomeTo(WorkspaceKeys.CHANGELOG);
        click(WorkspaceKeys.CHANGELOG);
        check(confirmedLink().equals("https://brener-fregulia.github.io/Unified/pt-BR/changelog/"),
                "pt-BR changelog");
        dismissConfirmation();
        back();
        language("en_us");
    }

    // ---- UPD2: update checks, with a controlled source and a throwaway key; the network is never used ----

    private void updates() {
        // The production build: opt-in, nothing asked, and without a production key it says that it cannot verify.
        check(!WorkspacePreferences.shared().isUpdateChecks(), "automatic update checks are off by default");
        check(ctx.computeOnClient(mc -> ClientUpdates.checker().status().state())
                == unified.update.UpdateStatus.State.UNSUPPORTED, "no trusted key: unsupported");
        ClientUpdates.Installed installed = ClientUpdates.installed();
        unified.core.version.UnifiedVersion version = unified.core.version.UnifiedVersion.parse(installed.version());
        String newer = version.minecraft() + ".9";
        UpdateFixture fixture = new UpdateFixture(version, installed.minecraft(), newer);
        ctx.runOnClient(mc -> ClientUpdates.install(fixture::checker));
        open();
        check(texts().contains("Not checked yet."), "never checked: " + texts());
        check(locate(WorkspaceKeys.NAV_HOME_UPDATE).isEmpty(), "no mark before a check");
        check(fixture.requests() == 0, "opening the settings asks nothing");
        // An answer that is not signed by the trusted key is never shown as an update.
        fixture.forge(true);
        scrollHomeTo(WorkspaceKeys.UPDATES_CHECK);
        click(WorkspaceKeys.UPDATES_CHECK);
        waitForText("Status unknown");
        check(!texts().contains(newer) && locate(WorkspaceKeys.UPDATES_OPEN).isEmpty(), "a forged answer offers nothing");
        // A verified newer version: the text, the Home mark and the release page, opened only after confirming.
        fixture.forge(false);
        scrollHomeTo(WorkspaceKeys.UPDATES_CHECK);
        click(WorkspaceKeys.UPDATES_CHECK);
        waitForText("Unified " + newer + " is available.");
        check(texts().contains("Last check:"), "the time of the last check is shown");
        check(locate(WorkspaceKeys.NAV_HOME_UPDATE).isPresent(), "the Home row carries the quiet mark");
        scrollHomeTo(WorkspaceKeys.UPDATES_OPEN);
        shot("34-update-available");
        click(WorkspaceKeys.UPDATES_OPEN);
        check(confirmedLink().equals("https://github.com/brener-fregulia/Unified/releases/tag/client/v" + newer),
                "the release page asks for confirmation");
        dismissConfirmation();
        int asked = fixture.requests();
        // The preferences are saved at once; a check in the last 24 hours means none is started now.
        scrollHomeTo(WorkspaceKeys.UPDATES_AUTO_OFF);
        click(WorkspaceKeys.UPDATES_AUTO_OFF);
        check(WorkspacePreferences.shared().isUpdateChecks(), "automatic checks turned on");
        ctx.waitTicks(20);
        check(fixture.requests() == asked, "not due: nothing asked");
        scrollHomeTo(WorkspaceKeys.UPDATES_AUTO_ON);
        click(WorkspaceKeys.UPDATES_AUTO_ON);
        check(!WorkspacePreferences.shared().isUpdateChecks(), "and off again");
        back();
        // Portuguese fits too.
        language("pt_br");
        open();
        scrollHomeTo(WorkspaceKeys.UPDATES_OPEN);
        shot("35-update-available-pt-br");
        back();
        language("en_us");
        // Leave the production checker behind.
        ctx.runOnClient(mc -> ClientUpdates.install(() -> unified.update.UpdateChecker.create(
                unified.release.Product.CLIENT, unified.release.Platform.FABRIC, installed.version(),
                installed.minecraft(), 0, 0, fixture.directory(), (message, error) -> { })));
    }

    // ---- Import and export (unified-config-bundle-v1.md). Last: the import waits for the second launch ----

    private static final String ZOOM_KEY = "qol_unified.key.zoom";

    private static void setChatHeads(boolean on) {
        QolUnifiedClient.core().saveAndApply(Map.of("chat_heads",
                QolUnifiedClient.core().choices().get("chat_heads").withEnabled(on)));
    }

    private static void setZoomKey(Minecraft mc, String key) {
        unified.client.era.EraKeys.get(ZOOM_KEY).setKey(InputConstants.getKey(key));
        net.minecraft.client.KeyMapping.resetMapping();
        mc.options.save();
    }

    private void importAndExport() {
        // Export with Chat Heads OFF and Zoom on J, then go back to the other values.
        ctx.runOnClient(mc -> {
            setChatHeads(false);
            setZoomKey(mc, "key.keyboard.j");
        });
        openTransfer();
        check(texts().contains("No files in the folder yet."), "an empty folder says so: " + texts());
        shot("36-transfer-empty");
        click(WorkspaceKeys.TRANSFER_EXPORT_NOW);
        waitForText("Saved as unified-config-");
        List<Path> bundles = ConfigTransfers.transfer().bundles();
        check(bundles.size() == 1, "one bundle written");
        byte[] exported = configBytes();
        ctx.runOnClient(mc -> {
            setChatHeads(true);
            setZoomKey(mc, "key.keyboard.c");
        });
        byte[] current = configBytes();
        check(!java.util.Arrays.equals(exported, current), "the two configurations differ");
        // A file that is no bundle, dropped on the window, is refused and offers nothing.
        Path wrong = ConfigTransfers.transfer().folder().resolve("wrong.zip");
        try {
            Files.writeString(wrong, "not a bundle");
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        ctx.runOnClient(mc -> ClientEra.screen(mc).onFilesDrop(List.of(wrong)));
        waitForText("This is not a Unified settings file.");
        check(locate(WorkspaceKeys.TRANSFER_IMPORT).isEmpty(), "nothing to import");
        // The preview names what differs and changes nothing.
        ctx.runOnClient(mc -> ClientEra.screen(mc).onFilesDrop(bundles));
        waitForText("Different values: 1");
        check(texts().contains("Features: Chat Heads"), "the changed feature is named: " + texts());
        shot("37-transfer-preview");
        check(java.util.Arrays.equals(current, configBytes()), "a preview writes nothing");
        // Import, cancel, and import again; the running client keeps its settings.
        click(WorkspaceKeys.TRANSFER_IMPORT);
        waitForText("Import ready");
        shot("38-transfer-pending");
        click(WorkspaceKeys.TRANSFER_CANCEL);
        waitForText("Import cancelled. Nothing changed.");
        check(!ConfigTransfers.transfer().isPending(), "cancelled");
        language("pt_br");
        ctx.runOnClient(mc -> ClientEra.screen(mc).onFilesDrop(bundles));
        waitForText("Recursos: ");
        shot("39-transfer-preview-pt-br");
        click(WorkspaceKeys.TRANSFER_IMPORT);
        waitForText("Importação pronta");
        shot("40-transfer-pending-pt-br");
        language("en_us");
        check(ConfigTransfers.transfer().isPending() && java.util.Arrays.equals(current, configBytes())
                && QolUnifiedClient.core().choices().get("chat_heads").enabled(), "waiting, nothing applied");
        click(WorkspaceKeys.TRANSFER_DONE);
        ctx.waitForScreen(UnifiedSettingsScreen.class);
        ctx.setScreen(TitleScreen::new);
    }

    /** Second launch: the import was applied before the components read their files; the backup undoes it. */
    private void importAfterRestart() {
        check(!QolUnifiedClient.core().choices().get("chat_heads").enabled()
                && QolUnifiedClient.core().lifecycle().state("chat_heads").name().equals("INACTIVE"),
                "the imported choice is in effect");
        check(DevKeyMappings.ZOOM_KEYS.contains("key.keyboard.j"), "the imported key was set: "
                + DevKeyMappings.ZOOM_KEYS);
        check(!ConfigTransfers.transfer().isPending(), "applied once");
        openTransfer();
        check(texts().contains("Your settings were imported.") && texts().contains("before-import-"),
                "the result names the backup: " + texts());
        shot("41-transfer-applied");
        String backup = java.util.Objects.requireNonNull(ConfigTransfers.applied()).backup();
        var preview = ctx.computeOnClient(mc -> {
            try {
                return ConfigTransfers.transfer().preview(ConfigTransfers.transfer().folder().resolve(backup));
            } catch (IOException e) {
                throw new AssertionError(e);
            }
        });
        check(preview.parts().stream().anyMatch(p -> p.features().equals(java.util.Set.of("chat_heads")))
                && "key.keyboard.c".equals(preview.bundle().keys().get(ZOOM_KEY)), "the backup holds the values before");
        ctx.runOnClient(mc -> {
            setChatHeads(true);
            setZoomKey(mc, "key.keyboard.c");
            for (Path bundle : ConfigTransfers.transfer().bundles()) {
                try {
                    Files.delete(bundle);
                } catch (IOException e) {
                    throw new AssertionError(e);
                }
            }
        });
        ctx.setScreen(TitleScreen::new);
    }

    /** Home, then its "Import and export" row. */
    private void openTransfer() {
        open();
        scrollHomeTo(WorkspaceKeys.TRANSFER_OPEN);
        click(WorkspaceKeys.TRANSFER_OPEN);
        ctx.waitForScreen(ConfigTransferScreen.class);
        ctx.waitTicks(2);
    }

    private static unified.settings.ui.HomeList rows(Minecraft mc) {
        return switch (ClientEra.screen(mc)) {
            case UnifiedSettingsScreen settings -> settings.homeList();
            case ConfigTransferScreen transfer -> transfer.list();
            case null, default -> null;
        };
    }

    /** Every text of the rows on Home or on the import and export screen. */
    private String texts() {
        return ctx.computeOnClient(mc -> rows(mc).texts().stream()
                .map(net.minecraft.network.chat.Component::getString).collect(java.util.stream.Collectors.joining("\n")));
    }

    private void waitForText(String text) {
        ctx.waitFor(mc -> rows(mc) != null && rows(mc).texts().stream().anyMatch(t -> t.getString().contains(text)), 200);
        ctx.waitTicks(2);
    }

    /** The URL the vanilla confirmation screen on display would open; nothing is opened. */
    private String confirmedLink() {
        ctx.waitForScreen(net.minecraft.client.gui.screens.ConfirmLinkScreen.class);
        return ctx.computeOnClient(mc -> {
            try {
                var field = net.minecraft.client.gui.screens.ConfirmLinkScreen.class.getDeclaredField("url");
                field.setAccessible(true);
                return field.get(ClientEra.screen(mc)).toString();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    /** Escape on the confirmation: declines, and vanilla returns to the settings screen. */
    private void dismissConfirmation() {
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitForScreen(UnifiedSettingsScreen.class);
        ctx.waitTicks(2);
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

    /**
     * Scrolls the Home panel until the preferences are inside it (they can be below the fold, and since SC9.3 the
     * module list is longer, so scrolling to the end can carry them above the top).
     */
    private void scrollHomeToEnd() {
        scrollHomeTo(WorkspaceKeys.OPENING_HOME, WorkspaceKeys.OPENING_LAST);
    }

    /** Scrolls the Home panel until a widget with one of {@code keys} is fully inside it. */
    private void scrollHomeTo(String... keys) {
        java.util.Set<String> wanted = java.util.Set.of(keys);
        for (int step = 0; step < 60; step++) {
            int amount = step * 10;
            ctx.runOnClient(mc -> {
                var list = screen(mc).homeList();
                list.setScrollAmount(amount);
                // Only visible rows are drawn, and a row places its widgets when drawn: forget earlier positions.
                list.widgets().forEach(w -> w.setY(-1000));
            });
            ctx.waitTicks(2);
            if (homeShows(wanted)) {
                return;
            }
        }
        throw new AssertionError("never came into view: " + wanted + " " + ctx.computeOnClient(mc -> {
            var list = screen(mc).homeList();
            return "list " + list.getY() + "-" + list.getBottom() + " max " + list.maxScrollAmount() + " widgets "
                    + list.widgets().stream().map(w -> w.getMessage().getString() + "@" + w.getY()).toList();
        }));
    }

    private boolean homeShows(java.util.Set<String> wanted) {
        return ctx.computeOnClient(mc -> {
            var list = screen(mc).homeList();
            return list.widgets().stream().anyMatch(w -> w.getMessage().getContents() instanceof TranslatableContents t
                    && wanted.contains(t.getKey())
                    && w.getY() >= list.getY() && w.getY() + w.getHeight() <= list.getBottom());
        });
    }

    /** Whether Home is shown (and its panel built) is {@code expected}. */
    private boolean home(boolean expected) {
        return ctx.computeOnClient(mc -> screen(mc).navigation().isHome() == expected
                && (screen(mc).homeList() != null) == expected);
    }

    private static UnifiedSettingsScreen screen(Minecraft mc) {
        return (UnifiedSettingsScreen) ClientEra.screen(mc);
    }

    private static Path prefsFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("unified_settings").resolve("config.json");
    }

    private static String prefs() {
        try {
            return Files.readString(prefsFile());
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    /** Seeds a remembered selection, as a previous session that had another feature or module would have. */
    private static final class OpeningBehaviorAccess {
        static void remember(String module, String feature) throws IOException {
            unified.settings.config.WorkspacePreferences.shared().rememberFeature(module, feature);
        }
    }

    // ---- Switch: validated, saved and applied at once (settings-ux-v1.md §18) ----

    private void switchAutoApply() {
        byte[] before = configBytes();
        open();
        selectFeature("target_info");
        check(java.util.Arrays.equals(before, configBytes()), "navigation writes nothing");
        click(UiKeys.SWITCH_ON);
        check(locate(UiKeys.SWITCH_OFF).isPresent(), "switch shows OFF");
        check(QolUnifiedClient.core().lifecycle().state("target_info").name().equals("INACTIVE"),
                "applied at once");
        check(!QolUnifiedClient.core().choices().get("target_info").enabled() && config().contains("target_info"),
                "saved at once");
        check(ctx.computeOnClient(mc -> textOnScreen(mc, UiKeys.APPLIES_WHEN_ON)), "Applies when ON hint");
        shot("03-target-info-off");
        byte[] saved = configBytes();
        selectFeature("food_hud");
        selectFeature("target_info");
        check(java.util.Arrays.equals(saved, configBytes()), "no write for navigation");
        click(UiKeys.SWITCH_OFF);
        check(QolUnifiedClient.core().lifecycle().state("target_info").name().equals("ACTIVE"), "ON again at once");
        shot("03b-target-info-on");
        byte[] on = configBytes();
        back();
        check(java.util.Arrays.equals(on, configBytes()), "Back writes nothing more");
    }

    // ---- Keyboard: switch and sidebar key handlers ----

    private void keyboard() {
        open();
        selectFeature("chat_heads");
        boolean toggled = ctx.computeOnClient(mc -> {
            FeatureSwitch toggle = find(ClientEra.screen(mc), FeatureSwitch.class).orElseThrow();
            pressKey(toggle, InputConstants.KEY_RETURN);
            return !draft(mc).choice("chat_heads").enabled();
        });
        check(toggled && QolUnifiedClient.core().lifecycle().state("chat_heads").name().equals("INACTIVE"),
                "Enter toggles and applies");
        boolean space = ctx.computeOnClient(mc -> {
            FeatureSwitch toggle = find(ClientEra.screen(mc), FeatureSwitch.class).orElseThrow();
            pressKey(toggle, InputConstants.KEY_SPACE);
            return draft(mc).choice("chat_heads").enabled();
        });
        check(space && QolUnifiedClient.core().lifecycle().state("chat_heads").name().equals("ACTIVE"),
                "Space toggles back and applies");
        // Left collapses and Right expands a focused category row, without changing the selection.
        ctx.runOnClient(mc -> categoryKey(mc, FeatureCategory.CHAT_SOCIAL, InputConstants.KEY_LEFT));
        ctx.waitTicks(2);
        check(!expanded(FeatureCategory.CHAT_SOCIAL) && selected().equals("chat_heads"), "Left collapses");
        ctx.runOnClient(mc -> categoryKey(mc, FeatureCategory.CHAT_SOCIAL, InputConstants.KEY_RIGHT));
        ctx.waitTicks(2);
        check(expanded(FeatureCategory.CHAT_SOCIAL), "Right expands");
        // Tab moves focus through the screen's widgets.
        GuiEventListener before = ctx.computeOnClient(mc -> ClientEra.screen(mc).getFocused());
        ctx.getInput().pressKey(ClientEra.KEYBOARD.getOrCreate(InputConstants.KEY_TAB));
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc).getFocused()) != before, "Tab moves focus");
        shot("04-keyboard-focus");
        back();
    }

    // ---- Search: setting results reveal the row ----

    private void search() {
        open();
        type("mining");
        shot("05-search-mining");
        check(selected().equals("target_info"), "panel follows the first match");
        click("qol_unified.feature.target_info.setting.show_mining_progress");
        check(selected().equals("target_info"), "setting result selects its feature");
        shot("06-search-revealed");
        type("conteudo"); // accent-free query for "Content icon"/"Ícone do conteúdo" works in either language
        type("content icon");
        check(selected().equals("shulker_preview"), "setting name search");
        type("predominant");
        check(selected().equals("shulker_preview"), "enum option search");
        type("zzzz");
        check(ctx.computeOnClient(mc -> textOnScreen(mc, WorkspaceKeys.NO_MATCHES)), "empty results message");
        shot("07-search-empty");
        type("");
        check(expanded(FeatureCategory.INVENTORY), "clearing keeps the chosen feature's category open");
        back();
    }

    // ---- Tools return to the same feature ----

    private void tools() {
        open();
        selectFeature("keyboard_map");
        click(KeyboardMapTexts.OPEN_TOOL);
        ctx.waitForScreen(KeyboardMapScreen.class);
        ctx.runOnClient(mc -> ClientEra.screen(mc).onClose());
        ctx.waitForScreen(UnifiedSettingsScreen.class);
        check(selected().equals("keyboard_map") && expanded(FeatureCategory.CONTROLS),
                "Keyboard Map returns to the same feature");
        shot("08-back-from-keyboard-map");
        back();
    }

    // ---- Done persists once; reopening shows the saved value ----

    private void commit() {
        open();
        selectFeature("target_info");
        click("options.on"); // first boolean: show_blocks
        check(!QolUnifiedClient.core().choices().get("target_info").settings().getBoolean("show_blocks")
                && !QolUnifiedClient.core().lifecycle().effectiveSettings("target_info").getBoolean("show_blocks"),
                "boolean saved and applied at once");
        check(config().contains("\"show_blocks\": false"), "written to the file");
        byte[] once = configBytes();
        back();
        check(java.util.Arrays.equals(once, configBytes()), "closing commits nothing more");
        open();
        selectFeature("target_info");
        click("options.off");
        back();
        check(QolUnifiedClient.core().choices().get("target_info").settings().getBoolean("show_blocks"),
                "restored");
    }

    // ---- Responsive tiers and GUI scales ----

    private void sizes() {
        // 1100×760 at scale 3 is 366 GUI px wide: the drawer tier.
        int[][] windows = {{854, 480}, {1100, 760}, {1280, 720}, {1920, 1080}, {2560, 1080}};
        for (int[] window : windows) {
            ctx.getInput().resizeWindow(window[0], window[1]);
            for (int scale = 1; scale <= 4; scale++) {
                int s = scale;
                ctx.runOnClient(mc -> {
                    mc.options.guiScale().set(s);
                    mc.resizeGui();
                });
                ctx.waitTicks(2);
                if ((int) (double) ctx.computeOnClient(mc -> mc.getWindow().getGuiScale()) != s) {
                    continue;
                }
                open();
                selectFeatureSafely("food_hud");
                int width = ctx.computeOnClient(mc -> ClientEra.screen(mc).width);
                boolean compact = ctx.computeOnClient(mc -> ((UnifiedSettingsScreen) ClientEra.screen(mc)).compact());
                check(compact == (width < 400), "tier at " + width);
                shot("10-" + window[0] + "x" + window[1] + "-gui" + s);
                if (!compact) {
                    homeStaysVisible(window[0] + "x" + window[1] + " gui" + s);
                }
                if (compact) {
                    clickLiteral("☰");
                    shot("11-" + window[0] + "x" + window[1] + "-gui" + s + "-drawer");
                    if (locate("qol_unified.feature.target_info.name").isEmpty()) {
                        // Opened on Home: categories start collapsed.
                        click(UiKeys.category(FeatureCategory.HUD_INFORMATION));
                    }
                    click("qol_unified.feature.target_info.name");
                    check(selected().equals("target_info"), "drawer selection");
                    check(locate("qol_unified.feature.food_hud.name").isEmpty(), "drawer closes after choosing");
                    shot("12-" + window[0] + "x" + window[1] + "-gui" + s + "-after-drawer");
                }
                back();
            }
        }
        ctx.getInput().resizeWindow(854, 480);
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(2);
            mc.resizeGui();
        });
    }

    // ---- Persistent sidebar expansion (unified-settings-integration.md §29.3, FR1.1) ----

    private void sidebarPersistence() {
        open();
        check(home(true), "home mode");
        // Independent categories: HUD and Audio open, Inventory closed; each kept on reopening. (Module rows were
        // replaced by the module selector in SC9.3, §31; only categories expand.)
        for (FeatureCategory category : FeatureCategory.values()) {
            boolean open = category == FeatureCategory.HUD_INFORMATION || category == FeatureCategory.AUDIO;
            ctx.runOnClient(mc -> categoryKey(mc, category, open ? InputConstants.KEY_RIGHT : InputConstants.KEY_LEFT));
            ctx.waitTicks(1);
        }
        back();
        open();
        check(expanded(FeatureCategory.HUD_INFORMATION)
                && expanded(FeatureCategory.AUDIO) && !expanded(FeatureCategory.INVENTORY), "categories kept");
        shot("61-sidebar-categories");
        // A search opens every result and a chosen result's category, but saves nothing.
        String saved = prefs();
        type("shulker");
        click("qol_unified.feature.shulker_preview.name");
        check("shulker_preview".equals(selected()), "search result chosen");
        type("");
        check(expanded(FeatureCategory.INVENTORY), "the chosen feature's category stays open this session");
        check(withoutPages(prefs()).equals(withoutPages(saved)) && prefs().contains("\"last_feature\": \"shulker_preview\""),
                "search changed no saved expansion: " + prefs());
        back();
        open();
        check(!expanded(FeatureCategory.INVENTORY) && expanded(FeatureCategory.AUDIO),
                "reopened: the saved state, not the search's");
        // Last-feature mode: the restored feature's path opens, the saved choices stay.
        ctx.runOnClient(mc -> categoryKey(mc, FeatureCategory.AUDIO, InputConstants.KEY_LEFT));
        ctx.waitTicks(1);
        ctx.runOnClient(mc -> {
            try {
                screen(mc).preferences().setOpeningBehavior(OpeningBehavior.LAST_FEATURE);
                screen(mc).preferences().rememberFeature("qol_unified", "sound_control");
            } catch (IOException e) {
                throw new AssertionError(e);
            }
        });
        back();
        open();
        check("sound_control".equals(selected()) && "qol_unified".equals(activeModule())
                && expanded(FeatureCategory.AUDIO), "restored feature reachable");
        check(prefs().contains("\"qol_unified/audio\": false"),
                "the saved collapsed state is not overwritten by restoring: " + prefs());
        shot("62-sidebar-last-feature");
        back();
        // Through the Options button: the same saved state.
        setOpeningBehavior(OpeningBehavior.HOME);
        openOptions();
        click(unified.settings.ui.SettingsEntry.OPTIONS_BUTTON);
        ctx.waitForScreen(UnifiedSettingsScreen.class);
        check(home(true) && !expanded(FeatureCategory.INVENTORY), "via Options: the saved categories");
        back();
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc) instanceof OptionsScreen), "back to Options");
        ctx.setScreen(TitleScreen::new);
    }

    /** Leaves a known expansion for the "settingsrestart" scenario: QoL open with Audio and Controls; Optimizations closed. */
    private void sidebarForRestart() {
        setOpeningBehavior(OpeningBehavior.HOME);
        open();
        for (FeatureCategory category : FeatureCategory.values()) {
            boolean open = category == FeatureCategory.AUDIO || category == FeatureCategory.CONTROLS;
            ctx.runOnClient(mc -> categoryKey(mc, category, open ? InputConstants.KEY_RIGHT : InputConstants.KEY_LEFT));
            ctx.waitTicks(1);
        }
        back();
        ctx.setScreen(TitleScreen::new);
    }

    private void setOpeningBehavior(OpeningBehavior behavior) {
        ctx.runOnClient(mc -> {
            try {
                WorkspacePreferences.shared().setOpeningBehavior(behavior);
            } catch (IOException e) {
                throw new AssertionError(e);
            }
        });
    }

    /** The preferences without the remembered pages (global and per module, §31), which a selection changes. */
    private static String withoutPages(String prefs) {
        return prefs.replaceAll("(?s)\"last_feature_by_module\": \\{[^}]*\\}", "")
                .replaceAll("\"last_feature\": \"[^\"]*\"", "");
    }

    private static String lastFeature(String prefs) {
        var m = java.util.regex.Pattern.compile("\"last_feature\": \"([^\"]*)\"").matcher(prefs);
        return m.find() ? m.group(1) : "";
    }

    private String activeModule() {
        return ctx.computeOnClient(mc -> screen(mc).navigation().activeModule());
    }

    /** The module selector's module ids, in order (§31). */
    private List<String> tabs() {
        return ctx.computeOnClient(mc -> screen(mc).moduleTabs().stream().map(ModuleTab::moduleId).toList());
    }

    /** Clicks the tab of {@code moduleId} with the simulated mouse, as a player would. */
    private void clickTab(String moduleId) {
        double[] at = ctx.computeOnClient(mc -> {
            ModuleTab tab = screen(mc).moduleTabs().stream().filter(t -> t.moduleId().equals(moduleId)).findFirst()
                    .orElseThrow(() -> new AssertionError("no tab " + moduleId));
            int scale = (int) mc.getWindow().getGuiScale(); // a whole number
            return new double[] {(tab.getX() + tab.getWidth() / 2.0) * scale, (tab.getY() + tab.getHeight() / 2.0) * scale};
        });
        ctx.getInput().setCursorPos(at[0], at[1]);
        ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTicks(2);
    }

    /** The module ids of every sidebar row below Home. */
    private java.util.Set<String> sidebarModules() {
        return ctx.computeOnClient(mc -> screen(mc).navRows().stream()
                .filter(r -> r.kind() != unified.settings.ui.WorkspaceNavigation.Kind.HOME)
                .map(unified.settings.ui.WorkspaceNavigation.Row::moduleId)
                .collect(java.util.stream.Collectors.toSet()));
    }

    // ---- Module selector (unified-settings-integration.md §31, SC9.3 addendum) ----

    private void moduleNavigation() {
        open();
        check(tabs().equals(List.of("qol_unified", "unified_optimizations", "unified_server")), "tabs " + tabs());
        check(ctx.computeOnClient(mc -> screen(mc).moduleTabs().stream().map(t -> t.getMessage().getString())
                .toList()).equals(List.of("Unified: QoL", "Unified: Optimizations", "Unified Server")),
                "English tab labels");
        check(sidebarModules().equals(java.util.Set.of("qol_unified")), "sidebar holds QoL only: " + sidebarModules());
        shot("70-modules-qol");
        // Independent page memory: QoL on Shulker Preview, Optimizations on its second feature.
        selectFeature("shulker_preview");
        clickTab("unified_optimizations");
        check("unified_optimizations".equals(activeModule()), "Optimizations active");
        check(sidebarModules().equals(java.util.Set.of("unified_optimizations")),
                "contextual sidebar: " + sidebarModules());
        String optFirst = selected();
        String optSecond = ctx.computeOnClient(mc -> screen(mc).navigation().modules().stream()
                .filter(m -> m.id().equals("unified_optimizations")).findFirst().orElseThrow().features().get(1).id());
        ctx.runOnClient(mc -> screen(mc).select("unified_optimizations", optSecond));
        ctx.waitTicks(2);
        check(optSecond.equals(selected()) && !optSecond.equals(optFirst), "Optimizations' second page");
        shot("71-modules-optimizations");
        clickTab("unified_server");
        check("unified_server".equals(activeModule()) && "overview".equals(selected()), "server Overview first");
        check(sidebarModules().equals(java.util.Set.of("unified_server")), "server sidebar: " + sidebarModules());
        check(ctx.computeOnClient(mc -> serverPanelShows(mc, "unified_client.server.state.no_world")),
                "Overview: not connected (title screen)");
        shot("72-modules-server-no-world");
        clickTab("qol_unified");
        check("shulker_preview".equals(selected()), "QoL remembers its own page");
        clickTab("unified_optimizations");
        check(optSecond.equals(selected()), "Optimizations remembers its own page");
        // Keyboard: Right on a focused tab moves to the next module and keeps focus on the selector.
        ctx.runOnClient(mc -> pressKey(screen(mc).moduleTabs().stream().filter(t -> t.moduleId().equals("unified_optimizations"))
                .findFirst().orElseThrow(), InputConstants.KEY_RIGHT));
        ctx.waitTicks(2);
        check("unified_server".equals(activeModule()), "Right: next module");
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc).getFocused() instanceof ModuleTab t
                && t.moduleId().equals("unified_server")), "focus stays on the selector");
        ctx.runOnClient(mc -> pressKey(screen(mc).moduleTabs().stream().filter(t -> t.moduleId().equals("unified_server"))
                .findFirst().orElseThrow(), InputConstants.KEY_RIGHT));
        ctx.waitTicks(2);
        check("qol_unified".equals(activeModule()), "Right wraps to the first module");
        // An unsaved (invalid) QoL draft survives switching modules; switching never applies or discards it.
        selectFeature("food_hud");
        ctx.runOnClient(mc -> QolWorkspace.of(ClientEra.screen(mc)).orElseThrow().pendingText("food_hud",
                "sc93_draft", "abc", net.minecraft.network.chat.Component.literal("invalid")));
        byte[] before = configBytes();
        clickTab("unified_server");
        clickTab("qol_unified");
        check(ctx.computeOnClient(mc -> QolWorkspace.of(ClientEra.screen(mc)).orElseThrow()
                .pendingText("food_hud", "sc93_draft").isPresent()), "the unsaved QoL draft is kept");
        ctx.runOnClient(mc -> QolWorkspace.of(ClientEra.screen(mc)).orElseThrow().pendingText("food_hud", "sc93_draft",
                null, net.minecraft.network.chat.Component.empty()));
        check(java.util.Arrays.equals(before, configBytes()), "switching saved nothing");
        // The last page of each module is saved for the next session.
        check(prefs().contains("\"last_feature_by_module\"") && prefs().contains("\"unified_optimizations\": \""
                + optSecond + "\""), "per-module pages saved: " + prefs());
        // Portuguese labels.
        language("pt_br");
        check(ctx.computeOnClient(mc -> screen(mc).moduleTabs().get(2).getMessage().getString()).equals("Unified Server"),
                "pt_br server tab");
        clickTab("unified_server");
        check(ctx.computeOnClient(mc -> serverPanelShows(mc, "unified_client.server.state.no_world")),
                "pt_br Overview");
        shot("73-modules-server-pt-br");
        language("en_us");
        // Small windows: the selector stays inside the window and keeps every module reachable.
        int[][] windows = {{854, 480}, {640, 480}};
        for (int[] window : windows) {
            ctx.getInput().resizeWindow(window[0], window[1]);
            for (int scale : new int[] {2, 3, 4}) {
                ctx.runOnClient(mc -> {
                    mc.options.guiScale().set(scale);
                    mc.resizeGui();
                });
                ctx.waitTicks(3);
                boolean inside = ctx.computeOnClient(mc -> screen(mc).moduleTabs().size() == 3
                        && screen(mc).moduleTabs().stream().allMatch(t -> t.getX() >= 0
                        && t.getX() + t.getWidth() <= ClientEra.screen(mc).width && t.getWidth() >= 20));
                check(inside, "tabs inside the window at " + window[0] + "x" + window[1] + " gui" + scale);
                clickTab("unified_optimizations");
                check("unified_optimizations".equals(activeModule()), "tab works at " + window[0] + " gui" + scale);
                shot("74-modules-" + window[0] + "x" + window[1] + "-gui" + scale);
                clickTab("qol_unified");
            }
        }
        ctx.getInput().resizeWindow(854, 480);
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(2);
            mc.resizeGui();
        });
        ctx.waitTicks(2);
        back();
    }

    /** Whether the Unified Server panel shows a text with translation key {@code key}. */
    private static boolean serverPanelShows(Minecraft mc, String key) {
        var workspace = screen(mc).workspace("unified_server");
        if (!(workspace instanceof unified.serversettings.ServerSettingsWorkspace server) || server.list() == null) {
            return false;
        }
        return server.list().texts().stream().anyMatch(c -> c.getContents() instanceof TranslatableContents t
                && t.getKey().equals(key));
    }

    // ---- The Options screen button (unified-settings-integration.md §29.1, FR1.1) ----

    private void optionsButton() {
        int[][] windows = {{1920, 1080}, {3440, 1440}, {1280, 720}, {854, 480}};
        for (int[] window : windows) {
            ctx.getInput().resizeWindow(window[0], window[1]);
            for (int scale = 1; scale <= 4; scale++) {
                int s = scale;
                ctx.runOnClient(mc -> {
                    mc.options.guiScale().set(s);
                    mc.resizeGui();
                });
                ctx.waitTicks(2);
                if ((int) (double) ctx.computeOnClient(mc -> mc.getWindow().getGuiScale()) != s) {
                    continue;
                }
                openOptions();
                String where = window[0] + "x" + window[1] + " gui" + s;
                checkOptionsButton(where);
                if (window[0] == 1920 || window[0] == 3440 || window[0] == 854) {
                    shot("50-options-" + where.replace(' ', '-'));
                }
            }
        }
        // Resizing and changing the GUI scale while the screen is open re-place the one button.
        ctx.getInput().resizeWindow(1920, 1080);
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(2);
            mc.resizeGui();
        });
        openOptions();
        checkOptionsButton("1920x1080 gui2 before resizing");
        ctx.getInput().resizeWindow(1280, 720);
        ctx.waitTicks(3);
        checkOptionsButton("resized to 1280x720");
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(3);
            mc.resizeGui();
        });
        ctx.waitTicks(3);
        checkOptionsButton("GUI scale changed to 3 while open");
        shot("51-options-after-resize");
        // Keyboard: Tab goes Online -> the button -> the first grid button; Enter opens the workspace.
        ctx.runOnClient(mc -> ClientEra.screen(mc).setFocused(widget(mc, "options.online")));
        ctx.getInput().pressKey(ClientEra.KEYBOARD.getOrCreate(InputConstants.KEY_TAB));
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> unified.settings.ui.SettingsEntry.isOptionsButton(ClientEra.screen(mc).getFocused())),
                "Tab after Online focuses the Unified button");
        shot("52-options-button-focused");
        ctx.getInput().pressKey(ClientEra.KEYBOARD.getOrCreate(InputConstants.KEY_TAB));
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc).getFocused() == widget(mc, "options.skinCustomisation")),
                "then the first grid button");
        ctx.runOnClient(mc -> {
            ClientEra.screen(mc).setFocused(optionsButtonWidget(mc));
            pressKey(optionsButtonWidget(mc), InputConstants.KEY_RETURN);
        });
        ctx.waitForScreen(UnifiedSettingsScreen.class);
        ctx.waitTicks(2);
        back();
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc) instanceof OptionsScreen), "Back returns to Options");
        // The mouse opens it too, and Back again returns to the same Options screen.
        click(unified.settings.ui.SettingsEntry.OPTIONS_BUTTON);
        ctx.waitForScreen(UnifiedSettingsScreen.class);
        back();
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc) instanceof OptionsScreen), "Back returns to Options (mouse)");
        checkOptionsButton("after returning");
        // Portuguese label, same placement.
        language("pt_br");
        openOptions();
        check(ctx.computeOnClient(mc -> optionsButtonWidget(mc).getMessage().getString())
                .equals("Configurações do Unified…"), "pt_br label");
        checkOptionsButton("pt_br 1280x720 gui3");
        shot("53-options-pt-br");
        language("en_us");
        ctx.setScreen(TitleScreen::new);
        ctx.getInput().resizeWindow(854, 480);
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(2);
            mc.resizeGui();
        });
    }

    private void openOptions() {
        ctx.setScreen(() -> TestEra.options(new TitleScreen()));
        ctx.waitForScreen(OptionsScreen.class);
        ctx.waitTicks(2);
    }

    /**
     * Exactly one Unified button, centered between the FOV/Online row and the grid, aligned with the grid's two
     * columns, inside the screen, overlapping no widget, with its whole label visible.
     */
    private void checkOptionsButton(String where) {
        String problem = ctx.computeOnClient(mc -> {
            Screen screen = ClientEra.screen(mc);
            List<AbstractWidget> buttons = new ArrayList<>();
            List<AbstractWidget> others = new ArrayList<>();
            visit(screen, w -> (unified.settings.ui.SettingsEntry.isOptionsButton(w) ? buttons : others).add(w));
            if (buttons.size() != 1) {
                return buttons.size() + " Unified buttons";
            }
            AbstractWidget b = buttons.getFirst();
            AbstractWidget online = widget(mc, "options.online");
            AbstractWidget skin = widget(mc, "options.skinCustomisation");
            AbstractWidget sounds = widget(mc, "options.sounds");
            String geometry = b.getX() + "," + b.getY() + " " + b.getWidth() + "x" + b.getHeight() + " in "
                    + screen.width + "x" + screen.height;
            if (b.getY() < online.getBottom() + 4 || b.getBottom() > skin.getY() - 4) {
                return "not between the rows: " + geometry;
            }
            if (Math.abs((b.getY() - online.getBottom()) - (skin.getY() - b.getBottom())) > 1) {
                return "not vertically centered: " + geometry;
            }
            if (b.getX() != skin.getX() || b.getRight() != sounds.getRight()) {
                return "not aligned with the columns: " + geometry;
            }
            if (Math.abs(b.getX() + b.getRight() - screen.width) > 1) {
                return "not centered: " + geometry;
            }
            for (AbstractWidget w : others) {
                if (EraWidgets.visible(w) && EraTest.overlap(b.getRectangle(), w.getRectangle())) {
                    return "overlaps " + w.getMessage().getString() + ": " + geometry;
                }
            }
            if (b.getX() < 0 || b.getRight() > screen.width || b.getBottom() > screen.height) {
                return "off screen: " + geometry;
            }
            if (mc.font.width(b.getMessage()) > b.getWidth() - 8) {
                return "label clipped: " + geometry;
            }
            return null;
        });
        check(problem == null, "Options button at " + where + ": " + problem);
    }

    private static AbstractWidget optionsButtonWidget(Minecraft mc) {
        var found = new ArrayList<AbstractWidget>();
        visit(ClientEra.screen(mc), w -> {
            if (unified.settings.ui.SettingsEntry.isOptionsButton(w)) {
                found.add(w);
            }
        });
        return found.getFirst();
    }

    private static AbstractWidget widget(Minecraft mc, String key) {
        var found = new ArrayList<AbstractWidget>();
        visit(ClientEra.screen(mc), w -> {
            if (w.getMessage().getContents() instanceof TranslatableContents t && t.getKey().equals(key)) {
                found.add(w);
            }
        });
        if (found.isEmpty()) {
            throw new AssertionError("No widget " + key);
        }
        return found.getFirst();
    }

    /** Home is fixed above the scrolling sidebar: after scrolling to the end it is still on screen (§22.1). */
    private void homeStaysVisible(String where) {
        String problem = ctx.computeOnClient(mc -> {
            var screen = ClientEra.screen(mc);
            unified.settings.ui.NavList list = null;
            unified.settings.ui.NavList.RowButton home = null;
            for (var child : screen.children()) {
                if (child instanceof unified.settings.ui.NavList l) {
                    list = l;
                } else if (child instanceof unified.settings.ui.NavList.RowButton b
                        && b.getRow().kind() == unified.settings.ui.WorkspaceNavigation.Kind.HOME) {
                    home = b;
                }
            }
            if (list == null || home == null) {
                return "no sidebar or no fixed Home row";
            }
            list.setScrollAmount(Double.MAX_VALUE);
            if (list.buttons().stream().anyMatch(b -> b.getRow().kind()
                    == unified.settings.ui.WorkspaceNavigation.Kind.HOME)) {
                return "Home is also a scrolling row";
            }
            if (home.getBottom() > list.getY() || home.getY() < 0 || !EraWidgets.visible(home)) {
                return "Home at " + home.getY() + " is not above the list at " + list.getY();
            }
            return null;
        });
        check(problem == null, where + ": " + problem);
        check(locate(WorkspaceKeys.HOME).isPresent(), where + ": Home reachable after scrolling the sidebar");
    }

    /**
     * Regression (2026-12-13): the Chat Heads preview names Alex and Steve, so their heads are vanilla's own Alex (slim)
     * and Steve (wide) default skins, resolved by the game's skin cache, not whichever default skin a UUID hashes to.
     */
    private void chatHeadsSampleSkins() {
        List<String> skins = ctx.computeOnClient(mc -> unified.qol.feature.chatheads.ChatHeadsComparison
                .headsForDevelopment().stream()
                .map(unified.qol.feature.chatheads.PlayerHeads::skinForDevelopment).toList());
        check(skins.equals(List.of(EraTest.skin("minecraft:textures/entity/player/slim/alex.png", "SLIM"),
                EraTest.skin("minecraft:textures/entity/player/wide/steve.png", "WIDE"))), "Alex and Steve wear their own skins: " + skins);
        selectFeature("chat_heads");
        scrollPanel();
        shot("21f-chat-heads-preview-alex-steve");
    }

    // ---- Comparisons in a world (items are only available there) ----

    private void comparisonsInWorld() {
        check(ctx.computeOnClient(mc -> FeatureComparisons.itemsAvailable()), "items bound in a world");
        check(ctx.computeOnClient(mc -> FeatureComparisons.find("food_hud").isPresent()
                && FeatureComparisons.find("shulker_preview").isPresent()
                && FeatureComparisons.find("target_info").isPresent()), "comparisons for Food HUD, Shulker, Target Info");
        // FR1 audit: every feature a visual sample helps has one; the others deliberately have none.
        for (String id : java.util.List.of("effect_hud", "armor_hud", "enhanced_item_tooltip", "inventory_search",
                "chat_heads")) {
            check(ctx.computeOnClient(mc -> FeatureComparisons.find(id).map(c -> c.available()).orElse(false)),
                    "an available comparison for " + id);
        }
        for (String id : java.util.List.of("mouse_tweaks", "zoom", "keyboard_map", "sound_control",
                "enhanced_statistics", "unified_search")) {
            check(ctx.computeOnClient(mc -> FeatureComparisons.find(id).isEmpty()), "no comparison for " + id);
        }
        open();
        shot("20-food-hud-comparison-world");
        selectFeature("shulker_preview");
        shot("21-shulker-comparison-world");
        selectFeature("target_info");
        shot("21b-target-info-comparison-world");
        selectFeature("inventory_tabs");
        check(ctx.computeOnClient(mc -> FeatureComparisons.find("inventory_tabs").isPresent()),
                "a comparison for Inventory Tabs");
        scrollPanel();
        shot("21c-inventory-tabs-comparison-world");
        for (String id : java.util.List.of("effect_hud", "armor_hud", "enhanced_item_tooltip", "inventory_search",
                "chat_heads")) {
            selectFeature(id);
            scrollPanel();
            shot("21d-" + id + "-comparison");
            if (id.equals("enhanced_item_tooltip")) {
                // FR1.1: the QoL side's attack damage line, below the vanilla sample.
                scrollPanel();
                ctx.getInput().scroll(-15);
                ctx.waitTicks(2);
                shot("21d-" + id + "-comparison-qol-side");
            }
        }
        chatHeadsSampleSkins(); // the settings screen is open here
        // Samples follow the settings: Arabic levels, numeric durability, nested search off.
        retune("effect_hud", "use_roman_numerals", false);
        retune("armor_hud", "show_numeric_durability", true);
        retune("enhanced_item_tooltip", "use_roman_numerals", false);
        retune("inventory_search", "search_inside_containers", false);
        retune("food_hud", "saturation_overlay", false);
        for (String id : java.util.List.of("effect_hud", "armor_hud", "enhanced_item_tooltip", "inventory_search",
                "food_hud")) {
            selectFeature(id);
            scrollPanel();
            shot("21e-" + id + "-comparison-retuned");
        }
        retune("effect_hud", "use_roman_numerals", true);
        retune("armor_hud", "show_numeric_durability", false);
        retune("enhanced_item_tooltip", "use_roman_numerals", true);
        retune("inventory_search", "search_inside_containers", true);
        retune("food_hud", "saturation_overlay", true);
        selectFeature("enhanced_item_tooltip");
        ctx.getInput().resizeWindow(1920, 1080);
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(4);
            mc.resizeGui();
        });
        ctx.waitTicks(3);
        scrollPanel();
        shot("22-item-tooltip-comparison-gui4");
        ctx.getInput().resizeWindow(854, 480);
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(2);
            mc.resizeGui();
        });
        back();
    }

    // ---- Experimental features (unified-settings-integration.md §23) ----

    private void experimentalGate() {
        // home() replaced the preferences file with nothing: the Core follows the fresh default.
        ctx.runOnClient(mc -> QolUnifiedClient.core().refreshExperimentalGate());
        check(!ExperimentalFeatures.enabled(), "experimental features OFF by default");
        check(QolUnifiedClient.core().lifecycle().state("inventory_tabs").name().equals("INACTIVE"),
                "Inventory Tabs does not run with the gate OFF");
        byte[] qolBefore = configBytes();
        open();
        check(home(true), "Home");
        scrollHomeTo(WorkspaceKeys.EXPERIMENTAL_NO, WorkspaceKeys.EXPERIMENTAL_YES);
        check(locate(WorkspaceKeys.EXPERIMENTAL_NO).isPresent(), "Home shows experimental features: No");
        shot("40-home-experimental-off");
        selectFeature("inventory_tabs");
        check(!switchActive(), "Inventory Tabs switch locked");
        check(ctx.computeOnClient(mc -> textOnScreen(mc, UiKeys.EXPERIMENTAL_HINT)), "the experimental hint");
        shot("41-inventory-tabs-locked");
        click(WorkspaceKeys.HOME);
        scrollHomeTo(WorkspaceKeys.EXPERIMENTAL_NO, WorkspaceKeys.EXPERIMENTAL_YES);
        click(WorkspaceKeys.EXPERIMENTAL_NO);
        check(ExperimentalFeatures.enabled(), "gate ON");
        check(prefs().contains("\"experimental_features_enabled\": true"), "saved in unified_settings/config.json");
        check(QolUnifiedClient.core().lifecycle().state("inventory_tabs").name().equals("ACTIVE"),
                "Inventory Tabs runs at once, following its kept choice");
        scrollHomeTo(WorkspaceKeys.EXPERIMENTAL_NO, WorkspaceKeys.EXPERIMENTAL_YES);
        check(locate(WorkspaceKeys.EXPERIMENTAL_YES).isPresent(), "Home shows Yes");
        shot("42-home-experimental-on");
        selectFeature("inventory_tabs");
        check(switchActive(), "Inventory Tabs switch unlocked without reopening");
        check(!ctx.computeOnClient(mc -> textOnScreen(mc, UiKeys.EXPERIMENTAL_HINT)), "no hint when unlocked");
        shot("43-inventory-tabs-unlocked");
        click(WorkspaceKeys.HOME);
        scrollHomeTo(WorkspaceKeys.EXPERIMENTAL_NO, WorkspaceKeys.EXPERIMENTAL_YES);
        click(WorkspaceKeys.EXPERIMENTAL_YES);
        check(!ExperimentalFeatures.enabled(), "gate OFF again");
        check(QolUnifiedClient.core().lifecycle().state("inventory_tabs").name().equals("INACTIVE"),
                "Inventory Tabs stops at once");
        check(java.util.Arrays.equals(qolBefore, configBytes()), "the gate never rewrites QoL's config");
        back();
    }

    /**
     * Changes one boolean setting through the Core, as the panel's switch does. The open panel keeps showing its own
     * draft value; only the comparisons, which read the live settings, are checked here.
     */
    private void retune(String id, String key, boolean value) {
        ctx.runOnClient(mc -> {
            var core = QolUnifiedClient.core();
            core.saveAndApply(java.util.Map.of(id, core.choices().get(id).withSettings(
                    core.choices().get(id).settings().with(key, value))));
        });
        ctx.waitTicks(2);
    }

    /** Scrolls the feature panel down with the wheel, as a player would, to show the comparison. */
    private void scrollPanel() {
        ctx.getInput().setCursorPos(ctx.computeOnClient(mc -> mc.getWindow().getScreenWidth() * 0.7),
                ctx.computeOnClient(mc -> mc.getWindow().getScreenHeight() * 0.6));
        ctx.getInput().scroll(-3);
        ctx.waitTicks(2);
    }

    private boolean switchActive() {
        return ctx.computeOnClient(mc -> find(ClientEra.screen(mc), unified.qol.ui.screen.FeatureSwitch.class)
                .map(w -> w.active).orElseThrow());
    }

    private static void setGate(boolean on) {
        try {
            ExperimentalFeatures.setEnabled(on);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    // ---- Helpers ----

    private void open() {
        ctx.setScreen(() -> QolWorkspace.open(ClientEra.screen(Minecraft.getInstance()), null));
        ctx.waitForScreen(UnifiedSettingsScreen.class);
        ctx.waitTicks(2);
    }

    private void back() {
        click(WorkspaceKeys.BACK);
        ctx.waitTicks(2);
    }

    private String selected() {
        return ctx.computeOnClient(mc -> ((UnifiedSettingsScreen) ClientEra.screen(mc)).navigation().selected());
    }

    private boolean expanded(FeatureCategory category) {
        return ctx.computeOnClient(mc -> ((UnifiedSettingsScreen) ClientEra.screen(mc)).navigation().isExpanded(category.name().toLowerCase(java.util.Locale.ROOT)));
    }

    private static unified.qol.ui.SettingsDraft draft(Minecraft mc) {
        return QolWorkspace.of(ClientEra.screen(mc)).orElseThrow().draft();
    }

    /** Clicks the feature's row, expanding its category first when needed. */
    private void selectFeature(String id) {
        // An experimental feature's sidebar row reads "Name (Experimental)" (§23).
        String nameKey = QolUnifiedClient.core().registry().require(id).maturity()
                == unified.qol.core.FeatureMaturity.EXPERIMENTAL
                ? WorkspaceKeys.NAV_EXPERIMENTAL : "qol_unified.feature." + id + ".name";
        if (locate(nameKey).isEmpty()) {
            // The development fixtures add many features; collapse open categories (Left key, as a player would)
            // so the wanted category row is inside the sidebar before clicking it.
            for (FeatureCategory open : FeatureCategory.values()) {
                if (expanded(open)) {
                    ctx.runOnClient(mc -> categoryKey(mc, open, InputConstants.KEY_LEFT));
                    ctx.waitTicks(1);
                }
            }
            FeatureCategory category = QolUnifiedClient.core().registry().require(id).descriptor().category();
            // Scroll the sidebar with the wheel towards the category, like a player would.
            ctx.getInput().setCursorPos(ctx.computeOnClient(mc -> 40.0 * mc.getWindow().getGuiScale()),
                    ctx.computeOnClient(mc -> 100.0 * mc.getWindow().getGuiScale()));
            // Categories in the second half of the list are reached by scrolling down (US2.2 added Search, so
            // the halves are compared without integer division: Controls stays in the first half).
            ctx.getInput().scroll(category.ordinal() * 2 >= FeatureCategory.values().length ? -20 : 20);
            ctx.waitTicks(2);
            click(UiKeys.category(category));
        }
        // A long category can leave the row below the sidebar's visible area (SA2 made Inventory one row longer);
        // a clipped row is still laid out, and clicking it would hit the footer button drawn there. Scroll down with
        // the wheel, as a player would, until the row sits above the footer, then click it.
        for (int attempt = 0; attempt < 12 && !id.equals(selected()); attempt++) {
            if (attempt > 0 || !aboveFooter(nameKey)) {
                ctx.getInput().setCursorPos(ctx.computeOnClient(mc -> 40.0 * mc.getWindow().getGuiScale()),
                        ctx.computeOnClient(mc -> 100.0 * mc.getWindow().getGuiScale()));
                ctx.getInput().scroll(-1);
                ctx.waitTicks(2);
            }
            if (aboveFooter(nameKey)) {
                click(nameKey);
            }
        }
    }

    /** Whether the row's centre is above the footer buttons (Back on a feature page, otherwise the sidebar's end). */
    private boolean aboveFooter(String key) {
        Optional<double[]> row = locate(key);
        if (row.isEmpty()) {
            return false;
        }
        double limit = locate(WorkspaceKeys.BACK).map(back -> back[1])
                .orElseGet(() -> ctx.computeOnClient(mc -> (double) mc.getWindow().getHeight()));
        double margin = ctx.computeOnClient(mc -> 16.0 * mc.getWindow().getGuiScale());
        return row.get()[1] < limit - margin;
    }

    private void selectFeatureSafely(String id) {
        if (!ctx.computeOnClient(mc -> ((UnifiedSettingsScreen) ClientEra.screen(mc)).compact())) {
            selectFeature(id);
        }
    }

    private void categoryKey(Minecraft mc, FeatureCategory category, int key) {
        visit(ClientEra.screen(mc), w -> {
            if (w.getMessage().getContents() instanceof TranslatableContents t
                    && t.getKey().equals(UiKeys.category(category))) {
                pressKey(w, key);
            }
        });
    }

    private void type(String text) {
        ctx.runOnClient(mc -> {
            Screen screen = ClientEra.screen(mc);
            var box = (net.minecraft.client.gui.components.EditBox) screen.children().stream()
                    .filter(net.minecraft.client.gui.components.EditBox.class::isInstance).findFirst().orElseThrow();
            screen.setFocused(box);
            box.setValue(text);
        });
        ctx.waitTicks(2);
    }

    private static boolean textOnScreen(Minecraft mc, String key) {
        // Panel text rows are drawn, not widgets; the draft and navigation tell what the panel built. Here the
        // translated text is searched in the screen's narration-free text: widgets' messages and panel rows.
        var found = new boolean[1];
        visit(ClientEra.screen(mc), w -> {
            if (w.getMessage().getContents() instanceof TranslatableContents t && t.getKey().equals(key)) {
                found[0] = true;
            }
        });
        return found[0] || QolWorkspace.of(ClientEra.screen(mc)).map(w -> w.panelShows(key)).orElse(false);
    }

    private Optional<double[]> locate(String key) {
        return ctx.computeOnClient(mc -> {
            var found = new ArrayList<AbstractWidget>();
            visit(ClientEra.screen(mc), w -> {
                if (EraWidgets.visible(w) && w.isActive() && w.getMessage().getContents() instanceof TranslatableContents t
                        && t.getKey().equals(key) && w.getY() >= 0 && w.getY() < ClientEra.screen(mc).height) {
                    found.add(w);
                }
            });
            return found.stream().findFirst().map(w -> {
                int scale = (int) mc.getWindow().getGuiScale(); // a whole number
                return new double[] {(w.getX() + w.getWidth() / 2.0) * scale,
                    (w.getY() + w.getHeight() / 2.0) * scale};
            });
        });
    }

    private void click(String key) {
        double[] position = locate(key).orElseThrow(() -> new AssertionError("No active widget " + key));
        ctx.getInput().setCursorPos(position[0], position[1]);
        ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTicks(2);
    }

    private void clickLiteral(String text) {
        double[] position = ctx.computeOnClient(mc -> {
            var found = new ArrayList<Button>();
            visit(ClientEra.screen(mc), w -> {
                if (w instanceof Button b && b.getMessage().getString().equals(text)) {
                    found.add(b);
                }
            });
            Button b = found.getFirst();
            int scale = (int) mc.getWindow().getGuiScale(); // a whole number
            return new double[] {(b.getX() + b.getWidth() / 2.0) * scale, (b.getY() + b.getHeight() / 2.0) * scale};
        });
        ctx.getInput().setCursorPos(position[0], position[1]);
        ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTicks(2);
    }

    private static <T> Optional<T> find(GuiEventListener root, Class<T> type) {
        var found = new ArrayList<T>();
        visit(root, w -> {
            if (type.isInstance(w)) {
                found.add(type.cast(w));
            }
        });
        return found.stream().findFirst();
    }

    private static void visit(GuiEventListener listener, Consumer<AbstractWidget> action) {
        if (listener instanceof AbstractWidget widget) {
            action.accept(widget);
        }
        if (listener instanceof ContainerEventHandler container) {
            for (GuiEventListener child : List.copyOf(container.children())) {
                visit(child, action);
            }
        }
    }

    private static Path configFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("qol_unified").resolve("config.json");
    }

    private static byte[] configBytes() {
        try {
            return Files.exists(configFile()) ? Files.readAllBytes(configFile()) : new byte[0];
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static String config() {
        return new String(configBytes(), java.nio.charset.StandardCharsets.UTF_8);
    }

    private void shot(String name) {
        ctx.waitTicks(2);
        ctx.takeScreenshot("settings-" + name);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Check failed: " + message);
        }
    }

    /** A key press on one widget; the name table splits an event only when it is a variable. */
    private static boolean pressKey(net.minecraft.client.gui.components.events.GuiEventListener widget, int key) {
        KeyEvent event = TestEra.key(key, 0, 0);
        return widget.keyPressed(event);
    }
}
