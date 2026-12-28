package unified.qol.dev;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.debug.DebugOptionsScreen;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.client.era.ClientEra;
import unified.qol.QolUnifiedClient;
import unified.qol.core.CoreRuntime;
import unified.qol.core.FeatureState;
import unified.qol.core.color.ColorPickerScreen;
import unified.qol.core.color.ColorSwatch;
import unified.qol.core.debug.DebugTint;
import unified.qol.core.era.EraClient;
import unified.qol.core.era.EraDebugOptions;
import unified.qol.feature.enhanceddebug.DebugPalette;
import unified.qol.feature.enhanceddebug.EnhancedDebugHooks;
import unified.qol.feature.targetinfo.TargetInfoRenderer;
import unified.settings.ui.UnifiedSettingsScreen;
import unified.test.era.TestEra;

/**
 * Enhanced Debug (ED0–ED2, enhanced-debug-v1.md §9) in a disposable singleplayer world inside
 * {@code build/run-gametest-enhanceddebug}: vanilla appearance while off, the default palette, the F3 + F6 swatches
 * and the color picker (custom, reset, restore, search kept), GUI scales, a third-party entry, the Unified metric
 * section of the Enhanced Statistics settings, the entity count (empty, one, 24, more, mixed, named, neighbours,
 * vertical, movement, removal, rapid switching), Target Info beside it, reduced debug info, Portuguese, and the
 * vanilla debug profile left untouched. {@link #afterRestart()} checks the saved state after a real restart.
 */
final class EnhancedDebugGameTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified_dev");
    private static final String ED = "enhanced_debug";
    private static final String ES = "enhanced_statistics";
    private static final String METRIC = "entity_count";
    private static final String FOOD = "food_hud";
    private static final int VANILLA = 0xFFE0E0E0;
    private static final int VANILLA_VALUE = 0xFFD0D0D0; // 26.4 fact values
    private static final int CUSTOM = 0x55FFFF;
    private static final int RESTART_FPS = 0xFF6B6B;
    private static final int RESTART_METRIC = 0x55FF55;
    static final Identifier THIRD_PARTY = Identifier.fromNamespaceAndPath("unified_test_mod", "sample_line");
    static final String THIRD_PARTY_LINE = "Sample third-party line";

    private final ClientGameTestContext ctx;
    private TestServerContext server;

    EnhancedDebugGameTest(ClientGameTestContext ctx) {
        this.ctx = ctx;
    }

    /** A debug entry of another mod: its own namespace, no palette color; registered by {@link DevFixtures}. */
    static void registerThirdPartyEntry() {
        unified.test.era.TestEra.registerDebugEntry(THIRD_PARTY, new DebugScreenEntry() {
            @Override
            public void display(DebugScreenDisplayer displayer, Level level, LevelChunk clientChunk,
                    LevelChunk serverChunk) {
                unified.qol.core.era.EraDebug.debugLine(displayer, THIRD_PARTY_LINE);
            }
        });
    }

    void run() {
        on(core -> check(core.lifecycle().state(ED) == FeatureState.ACTIVE, "enabled by default"));
        ctx.runOnClient(mc -> DebugTint.record(true));
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            server = world.getServer();
            TestEra.waitForChunks(world);
            server.runCommand("gamemode creative @a");
            server.runCommand("difficulty easy");
            server.runCommand("time set noon");
            server.runCommand(TestEra.gameRule("max_entity_cramming", 0));
            server.runCommand("fill -6 99 -3 6 99 9 stone");
            server.runCommand("fill -6 100 -3 6 104 9 air");
            lookAtGroup();
            ctx.runOnClient(mc -> TestEra.debugStatus(mc, THIRD_PARTY, "inOverlay"));
            byte[] profile = debugProfile();
            colors();
            optionsScreen();
            check(java.util.Arrays.equals(profile, debugProfile()),
                    "the vanilla debug-profile.json is untouched by colors and swatches");
            metricSettings();
            counting();
            reducedDebugInfo();
            portuguese();
            disabled();
            check(java.util.Arrays.equals(profile, debugProfile()), "visibility modes unchanged by Enhanced Debug");
            prepareRestart();
        } finally {
            ctx.runOnClient(mc -> DebugTint.record(false));
        }
    }

    // ---- ED1: colors in the F3 overlay ----

    private void colors() {
        overlay(true);
        setEnabled(false);
        List<DebugTint.Drawn> vanilla = frame();
        check(!vanilla.isEmpty(), "the F3 overlay drew text");
        check(vanilla.stream().allMatch(d -> d.argb() == VANILLA || d.argb() == VANILLA_VALUE),
                "Enhanced Debug off: vanilla colors only " + colorsOf(vanilla));
        shot("01-f3-vanilla");

        setEnabled(true);
        List<DebugTint.Drawn> palette = frame();
        check(colorOf(palette, l -> l.contains(" fps T: ")) == argb(DebugPalette.PERFORMANCE), "fps green");
        check(hasColor(palette, DebugPalette.POSITION), "position cyan " + colorsOf(palette));
        check(hasColor(palette, DebugPalette.RESOURCES), "memory amber " + colorsOf(palette));
        check(colorOf(palette, THIRD_PARTY_LINE::equals) == VANILLA, "a third-party entry keeps its color");
        shot("02-f3-palette");

        // A live change: saved through the Core, drawn on the next frame.
        setColor("minecraft:fps", CUSTOM);
        check(colorOf(frame(), l -> l.contains(" fps T: ")) == argb(CUSTOM), "custom fps color applies at once");
        setColor(THIRD_PARTY.toString(), 0xFF8FD0);
        check(colorOf(frame(), THIRD_PARTY_LINE::equals) == argb(0xFF8FD0), "a third-party entry can be colored");
        shot("03-f3-custom");
        setColors(Map.of());
        check(colorOf(frame(), l -> l.contains(" fps T: ")) == argb(DebugPalette.PERFORMANCE), "back to palette");
    }

    // ---- ED1: F3 + F6 swatches and the color picker ----

    private void optionsScreen() {
        overlay(true);
        ctx.setScreen(DebugOptionsScreen::new);
        ctx.waitForScreen(DebugOptionsScreen.class);
        ctx.waitTicks(3);
        List<String> swatches = ctx.computeOnClient(mc -> {
            var names = new ArrayList<String>();
            visit(ClientEra.screen(mc), w -> {
                if (w instanceof ColorSwatch s) {
                    names.add(s.getMessage().getString());
                }
            });
            return names;
        });
        check(swatches.stream().anyMatch(s -> s.startsWith("Color of fps:")), "fps has a swatch " + swatches);
        check(swatches.stream().anyMatch(s -> s.startsWith("Color of sample_line:")), "third-party swatch");
        check(swatches.stream().noneMatch(s -> s.contains("chunk_borders") || s.contains("entity_hitboxes")),
                "renderer toggles have no swatch");
        check(swatches.stream().anyMatch(s -> s.equals("Color of fps: " + hex(DebugPalette.PERFORMANCE))),
                "fps swatch shows the palette color");
        shot("04-f3f6-swatches");
        layoutAtGuiScales();

        // Search, then the picker: custom hex, Done; the search is shown again afterwards.
        ctx.getInput().typeChars("fps");
        ctx.waitTicks(3);
        int rows = optionRows();
        clickWidget(w -> w instanceof ColorSwatch s && s.getMessage().getString().startsWith("Color of fps:"));
        ctx.waitForScreen(ColorPickerScreen.class);
        clickWidget(w -> w instanceof EditBox);
        ctx.getInput().pressKey(InputConstants.KEY_END);
        for (int i = 0; i < 8; i++) {
            ctx.getInput().pressKey(InputConstants.KEY_BACKSPACE);
        }
        ctx.getInput().typeChars("#55ffff");
        ctx.waitTicks(3);
        String hexText = searchText();
        int preview = colorOf(frame(), l -> l.contains(" fps T: "));
        check(preview == argb(CUSTOM), "live preview behind the picker: field " + hexText + " drawn "
                + Integer.toHexString(preview));
        check(customColors().isEmpty(), "nothing saved before Done");
        shot("05-picker");
        clickButton("gui.done");
        ctx.waitForScreen(DebugOptionsScreen.class);
        check(Integer.valueOf(CUSTOM).equals(customColors().get("minecraft:fps")), "Done saves the color");
        check(searchText().equals("fps") && optionRows() == rows, "search kept after the picker");
        check(colorOf(frame(), l -> l.contains(" fps T: ")) == argb(CUSTOM), "saved color drawn");
        shot("06-f3f6-custom");

        // Cancel keeps the saved color; Reset forgets it.
        clickWidget(w -> w instanceof ColorSwatch s && s.getMessage().getString().startsWith("Color of fps:"));
        ctx.waitForScreen(ColorPickerScreen.class);
        clickWidget(w -> w instanceof ColorSwatch s && s.getMessage().getString().startsWith("Color of Preset color 9:"));
        clickButton("gui.cancel");
        ctx.waitForScreen(DebugOptionsScreen.class);
        check(Integer.valueOf(CUSTOM).equals(customColors().get("minecraft:fps")), "Cancel keeps the color");
        check(colorOf(frame(), l -> l.contains(" fps T: ")) == argb(CUSTOM), "no preview after Cancel");
        clickWidget(w -> w instanceof ColorSwatch s && s.getMessage().getString().startsWith("Color of fps:"));
        ctx.waitForScreen(ColorPickerScreen.class);
        clickButton(ColorPickerScreen.RESET);
        ctx.waitForScreen(DebugOptionsScreen.class);
        check(!customColors().containsKey("minecraft:fps"), "Reset forgets the color");
        check(colorOf(frame(), l -> l.contains(" fps T: ")) == argb(DebugPalette.PERFORMANCE), "palette again");

        // Restore palette defaults, after confirmation.
        setColors(Map.of("minecraft:fps", CUSTOM, "minecraft:memory", 0xFF6B6B));
        clickWidget(w -> w instanceof ColorSwatch s && s.getMessage().getString().startsWith("Color of fps:"));
        ctx.waitForScreen(ColorPickerScreen.class);
        clickButton(ColorPickerScreen.RESTORE_ALL);
        ctx.waitForScreen(ConfirmScreen.class);
        shot("07-restore-confirm");
        clickButton("gui.yes");
        ctx.waitForScreen(DebugOptionsScreen.class);
        check(customColors().isEmpty(), "every custom color removed");
        ctx.setScreen(() -> null);
    }

    /** The swatch sits left of the mode buttons, inside the row and the screen, at every GUI scale. */
    private void layoutAtGuiScales() {
        ctx.getInput().resizeWindow(1920, 1080);
        for (int scale = 1; scale <= 4; scale++) {
            int s = scale;
            ctx.runOnClient(mc -> {
                mc.options.guiScale().set(s);
                mc.resizeGui();
            });
            // A fresh screen at the new scale, as a player who changes the scale and opens F3 + F6 again.
            ctx.setScreen(DebugOptionsScreen::new);
            ctx.waitForScreen(DebugOptionsScreen.class);
            ctx.waitTicks(4);
            String problem = ctx.computeOnClient(mc -> {
                var swatches = new ArrayList<ColorSwatch>();
                var buttons = new ArrayList<CycleButton<?>>();
                visit(ClientEra.screen(mc), w -> {
                    if (w instanceof ColorSwatch c) {
                        swatches.add(c);
                    } else if (w instanceof CycleButton<?> b) {
                        buttons.add(b);
                    }
                });
                int width = mc.getWindow().getGuiScaledWidth();
                int checked = 0;
                for (ColorSwatch swatch : swatches) {
                    var row = buttons.stream().filter(b -> b.getY() == swatch.getY() - 2).toList();
                    if (row.isEmpty()) {
                        continue; // a row scrolled out of view has not been laid out this frame
                    }
                    checked++;
                    int left = row.stream().mapToInt(AbstractWidget::getX).min().orElseThrow();
                    if (swatch.getX() + swatch.getWidth() + 4 != left || swatch.getX() < 0
                            || left + 3 * 60 > width) {
                        return "scale " + s + ": swatch " + swatch.getX() + " buttons " + left;
                    }
                }
                return checked == 0 ? "scale " + s + ": no laid-out row" : null;
            });
            check(problem == null, String.valueOf(problem));
            if (scale == 1 || scale == 4) {
                shot("04b-f3f6-scale-" + scale);
            }
        }
        ctx.getInput().resizeWindow(854, 480);
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(2);
            mc.resizeGui();
        });
        ctx.setScreen(DebugOptionsScreen::new);
        ctx.waitForScreen(DebugOptionsScreen.class);
        ctx.waitTicks(3);
    }

    // ---- ED2: the metric section of the Enhanced Statistics settings ----

    private void metricSettings() {
        // ED2.1: both Unified metrics default to Overlay, and Settings search finds both in the Enhanced Statistics
        // page.
        setMetrics(Map.of());
        check(ctx.computeOnClient(mc -> EnhancedDebugHooks.visibleMetrics(true).size() == 2
                && EnhancedDebugHooks.visibleMetrics(false).isEmpty()), "both metrics Overlay by default");
        ctx.setScreen(() -> unified.qol.ui.screen.QolWorkspace.open(new TitleScreen(), ED));
        ctx.waitForScreen(UnifiedSettingsScreen.class);
        for (String name : List.of("Mobs in the targeted block", "Food and saturation")) {
            typeSearch(name);
            String selected = ctx.computeOnClient(mc -> ((UnifiedSettingsScreen) ClientEra.screen(mc)).navigation()
                    .selected());
            check(ES.equals(selected), "search '" + name + "' finds the metric on the Enhanced Statistics page: "
                    + selected);
        }
        shot("09b-search-food-metric");
        typeSearch("");
        ctx.setScreen(() -> null);
        overlay(false);
        ctx.setScreen(() -> unified.qol.ui.screen.QolWorkspace.open(new TitleScreen(), ES));
        ctx.waitForScreen(UnifiedSettingsScreen.class);
        scrollPanelToEnd();
        check(textOnScreen("qol_unified.debug_metrics.section") || widgetExists("debug.entry.always"),
                "metric section shown");
        clickMetricMode("debug.entry.always");
        check("always".equals(metricMode()), "Always selected: " + metricMode());
        scrollPanelToEnd();
        shot("10-metric-section-always");
        clickMetricMode("debug.entry.overlay");
        check("overlay".equals(metricMode()), "Overlay selected");
        clickMetricMode("options.off");
        check("off".equals(metricMode()), "Off selected: " + metricMode());
        ctx.setScreen(() -> null);

        // Off, Overlay, Always in the F3 overlay, drawn once.
        lookAtGroup();
        summon("piglin", 0.5, 3.5, "", 1);
        setMetric("off", null);
        overlay(true);
        check(metricLines(frame()) == 0, "Off: not drawn");
        setMetric("overlay", null);
        check(metricLines(frame()) == 2, "Overlay: total and one type, once: " + texts(frame()));
        overlay(false);
        check(metricLines(frame()) == 0, "Overlay: hidden with the overlay closed");
        setMetric("always", null);
        check(metricLines(frame()) == 2, "Always: drawn with the overlay closed");
        check(colorOf(frame(), l -> l.startsWith("Mobs in block")) == argb(DebugPalette.ENTITIES), "metric color");
        setMetric("always", RESTART_METRIC);
        check(colorOf(frame(), l -> l.startsWith("Mobs in block")) == argb(RESTART_METRIC), "independent color");
        setMetric("always", null);

        foodMetric();

        // The Statistics screen replacement off changes neither the metric nor Enhanced Debug.
        setFeature(ES, false);
        on(core -> check(core.lifecycle().state(ED) == FeatureState.ACTIVE, "Enhanced Debug still active"));
        check(metricLines(frame()) == 2, "metric still drawn with Enhanced Statistics off");
        setFeature(ES, true);
        clearMobs();
    }

    // ---- ED2: the entity count ----

    private void counting() {
        setMetric("always", null);
        overlay(true);
        // Empty context: nothing targeted.
        ctx.runOnClient(mc -> {
            mc.player.setYRot(180);
            mc.player.setXRot(0);
        });
        ctx.waitTicks(3);
        check(count() == null, "no target, no count");
        check(texts(frame()).contains("Mobs in block: no mob targeted"), "empty line " + texts(frame()));
        check(label() == null, "no label without a target");
        lookAtGroup();

        summon("piglin", 0.5, 3.5, "", 1);
        expectCount(1, Map.of("minecraft:piglin", 1), "Piglin ×1");
        shot("20-one-piglin");
        summon("piglin", 0.5, 3.5, "", 23);
        expectCount(24, Map.of("minecraft:piglin", 24), "Piglin ×24");
        check(texts(frame()).contains("Mobs in block 0 100 3: 24"), "debug total line " + texts(frame()));
        shot("21-piglin-24");
        summon("piglin", 0.5, 3.5, "", 6);
        expectCount(30, Map.of("minecraft:piglin", 30), "Piglin ×30"); // no cramming cap is assumed
        clearMobs();

        summon("piglin", 0.5, 3.5, "", 20);
        summon("zombified_piglin", 0.5, 3.5, "", 4);
        var mixed = waitForCount(24);
        check(mixed.byType().equals(Map.of("minecraft:piglin", 20, "minecraft:zombified_piglin", 4)),
                "mixed groups " + mixed.byType());
        String target = mixed.targetType().equals("minecraft:piglin") ? "Piglin ×20 (24 in block)"
                : "Zombified Piglin ×4 (24 in block)";
        check(target.equals(label().text()), "mixed label " + label());
        check(texts(frame()).containsAll(List.of("  Piglin: 20", "  Zombified Piglin: 4")), "per-type lines");
        shot("22-mixed");
        clearMobs();

        // Named and unnamed instances of one type are one group.
        summon("piglin", 0.5, 3.5, ",CustomName:\"Bob\"", 2);
        summon("piglin", 0.5, 3.5, "", 3);
        expectCount(5, Map.of("minecraft:piglin", 5), "Piglin ×5");
        clearMobs();

        // Block membership: the floored feet position. 0.95 is in block x=0, 1.05 and 1.5 in x=1; y=101.2 is above.
        summon("piglin", 0.5, 3.5, "", 3);
        summon("piglin", 0.95, 3.5, "", 1);
        summon("piglin", 1.05, 3.5, "", 1);
        summon("piglin", 1.5, 3.5, "", 2);
        server.runCommand("summon piglin 0.5 101.2 3.5 {NoAI:1b,Silent:1b,PersistenceRequired:1b,"
                + "IsImmuneToZombification:1b}");
        expectCount(4, Map.of("minecraft:piglin", 4), "Piglin ×4");
        shot("23-neighbours");
        // Movement and removal are followed within a few ticks.
        server.runCommand("tp @e[type=piglin,x=0.95,y=100,z=3.5,distance=..0.01] 1.5 100 3.5");
        waitForCount(3);
        server.runCommand("tp @e[type=piglin,x=0.5,y=100,z=3.5,distance=..0.01,limit=1] 0 -300 0");
        server.runCommand("kill @e[y=-310,dy=20]");
        waitForCount(2);
        clearMobs();

        // Rapid switching between two groups: the count follows the target at once.
        summon("piglin", 0.5, 3.5, "", 3);
        summon("zombified_piglin", -1.5, 3.5, "", 2);
        ctx.waitTicks(5);
        for (int i = 0; i < 6; i++) {
            boolean second = i % 2 == 1;
            ctx.runOnClient(mc -> {
                mc.player.setYRot(second ? 33.7f : 0);
                mc.player.setXRot(second ? 10 : 12);
            });
            ctx.waitTicks(1);
            var view = count();
            check(view != null && view.block().equals(second ? "-2 100 3" : "0 100 3")
                    && view.total() == (second ? 2 : 3), "switch " + i + ": " + view);
        }
        lookAtGroup();

        // Target Info beside the label: both drawn in the same frame, not overlapping. Target Info hides while F3 is
        // open, so the overlay is closed; the metric is in Always mode.
        overlay(false);
        ctx.waitTicks(3);
        var label = label();
        boolean targetInfoDrawn = ctx.computeOnClient(mc -> TargetInfoRenderer.lastDrawn() != null);
        int[] panel = ctx.computeOnClient(mc -> TargetInfoRenderer.lastBounds());
        check(label != null && targetInfoDrawn, "label and Target Info both drawn: " + label + " " + targetInfoDrawn);
        check(label.y() >= panel[1] + panel[3] || label.y() + label.height() <= panel[1]
                || label.x() >= panel[0] + panel[2] || label.x() + label.width() <= panel[0],
                "label clear of Target Info: " + label + " vs " + java.util.Arrays.toString(panel));
        shot("24-with-target-info");
        overlay(true);
        clearMobs();
    }

    private void reducedDebugInfo() {
        summon("piglin", 0.5, 3.5, "", 3);
        waitForCount(3);
        server.runCommand(TestEra.gameRule("reduced_debug_info", true));
        check(waitFor(() -> ctx.computeOnClient(Minecraft::showOnlyReducedInfo)), "reduced debug info applied");
        overlay(true);
        ctx.waitTicks(3);
        check(metricLines(frame()) == 0, "metric hidden under reduced debug info");
        check(label() == null, "label hidden under reduced debug info");
        shot("25-reduced-debug-info");
        server.runCommand(TestEra.gameRule("reduced_debug_info", false));
        check(waitFor(() -> !ctx.computeOnClient(Minecraft::showOnlyReducedInfo)), "reduced debug info off");
        check(waitFor(() -> label() != null), "label back");
        clearMobs();
    }

    private void portuguese() {
        overlay(false);
        language("pt_br");
        summon("piglin", 0.5, 3.5, "", 20);
        summon("zombified_piglin", 0.5, 3.5, "", 4);
        var view = waitForCount(24);
        String piglin = ctx.computeOnClient(mc -> net.minecraft.client.resources.language.I18n.get(
                "entity.minecraft.piglin"));
        String zombified = ctx.computeOnClient(mc -> net.minecraft.client.resources.language.I18n.get(
                "entity.minecraft.zombified_piglin"));
        String expected = view.targetType().equals("minecraft:piglin") ? piglin + " ×20 (24 no bloco)"
                : zombified + " ×4 (24 no bloco)";
        check(expected.equals(label().text()), "pt_br label " + label());
        check(texts(frame()).contains("Criaturas no bloco 0 100 3: 24"), "pt_br total " + texts(frame()));
        shot("26-pt-br");
        overlay(false);
        ctx.setScreen(() -> unified.qol.ui.screen.QolWorkspace.open(new TitleScreen(), ES));
        ctx.waitForScreen(UnifiedSettingsScreen.class);
        scrollPanelToEnd();
        shot("27-pt-br-metric-section");
        ctx.setScreen(DebugOptionsScreen::new);
        ctx.waitForScreen(DebugOptionsScreen.class);
        ctx.waitTicks(3);
        shot("28-pt-br-f3f6");
        ctx.setScreen(() -> null);
        language("en_us");
        clearMobs();
    }

    private void disabled() {
        setColor("minecraft:fps", CUSTOM);
        summon("piglin", 0.5, 3.5, "", 2);
        waitForCount(2);
        setEnabled(false);
        overlay(true);
        List<DebugTint.Drawn> off = frame();
        check(off.stream().allMatch(d -> d.argb() == VANILLA || d.argb() == VANILLA_VALUE),
                "off: vanilla colors " + colorsOf(off));
        check(metricLines(off) == 0, "off: no metric");
        check(label() == null, "off: no label");
        ctx.setScreen(DebugOptionsScreen::new);
        ctx.waitForScreen(DebugOptionsScreen.class);
        ctx.waitTicks(3);
        check(!widgetMatches(w -> w instanceof ColorSwatch), "off: no swatches in F3 + F6");
        ctx.setScreen(() -> null);
        check(Integer.valueOf(CUSTOM).equals(customColors().get("minecraft:fps")), "off: saved colors kept");
        setEnabled(true);
        check(colorOf(frame(), l -> l.contains(" fps T: ")) == argb(CUSTOM), "on again: saved color back");
        clearMobs();
    }

    /** The state {@link #afterRestart()} expects. */
    private void prepareRestart() {
        setColors(Map.of("minecraft:fps", RESTART_FPS));
        setMetric("always", RESTART_METRIC);
        overlay(false);
    }

    /** After a real restart in the same game directory: colors and metric settings were saved. */
    void afterRestart() {
        ctx.runOnClient(mc -> DebugTint.record(true));
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            server = world.getServer();
            TestEra.waitForChunks(world);
            check(Integer.valueOf(RESTART_FPS).equals(customColors().get("minecraft:fps")), "color saved");
            check("always".equals(metricMode()), "metric mode saved");
            overlay(true);
            List<DebugTint.Drawn> drawn = frame();
            check(colorOf(drawn, l -> l.contains(" fps T: ")) == argb(RESTART_FPS), "saved color drawn");
            check(colorOf(drawn, l -> l.startsWith("Mobs in block")) == argb(RESTART_METRIC), "metric color saved");
            shot("30-after-restart");
        } finally {
            ctx.runOnClient(mc -> DebugTint.record(false));
        }
    }

    // ---- helpers ----

    private void lookAtGroup() {
        // Eye height 1.62, yaw 0 faces south: pitch 12 aims at a mob's body three blocks ahead (block 0 100 3).
        server.runCommand("tp @a 0.5 100 0.5 0 12");
        ctx.waitTicks(3);
    }

    private void summon(String type, double x, double z, String extra, int count) {
        for (int i = 0; i < count; i++) {
            server.runCommand("summon " + type + " " + x + " 100 " + z + " {NoAI:1b,Silent:1b,PersistenceRequired:1b,"
                    + "IsImmuneToZombification:1b" + extra + "}");
        }
        ctx.waitTicks(3);
    }

    private void clearMobs() {
        server.runCommand("tp @e[type=!player] 0 -300 0");
        server.runCommand("kill @e[type=!player]");
        ctx.waitTicks(5);
    }

    private EnhancedDebugHooks.CountView count() {
        return ctx.computeOnClient(mc -> EnhancedDebugHooks.entityCount());
    }

    private EnhancedDebugHooks.LabelView label() {
        ctx.waitTicks(1);
        return ctx.computeOnClient(mc -> EnhancedDebugHooks.lastLabel());
    }

    private EnhancedDebugHooks.CountView waitForCount(int total) {
        check(waitFor(() -> {
            var view = count();
            return view != null && view.total() == total;
        }), "count " + total + ": " + count());
        return count();
    }

    private void expectCount(int total, Map<String, Integer> byType, String labelText) {
        var view = waitForCount(total);
        check(view.block().equals("0 100 3"), "targeted block " + view.block());
        check(view.byType().equals(byType), "groups " + view.byType());
        var label = label();
        check(label != null && label.text().equals(labelText), "label " + label);
        check(label.argb() == argb(DebugPalette.ENTITIES), "label color");
    }

    private boolean waitFor(java.util.function.BooleanSupplier condition) {
        for (int i = 0; i < 100; i++) {
            if (condition.getAsBoolean()) {
                return true;
            }
            ctx.waitTicks(1);
        }
        return false;
    }

    private List<DebugTint.Drawn> frame() {
        ctx.waitTicks(3);
        return ctx.computeOnClient(mc -> DebugTint.recorded());
    }

    private static int metricLines(List<DebugTint.Drawn> drawn) {
        int n = 0;
        for (DebugTint.Drawn d : drawn) {
            if (d.text().startsWith("Mobs in block") || d.text().startsWith("  Piglin")
                    || d.text().startsWith("  Zombified")) {
                n++;
            }
        }
        return n;
    }

    private static List<String> texts(List<DebugTint.Drawn> drawn) {
        return drawn.stream().map(DebugTint.Drawn::text).toList();
    }

    private static int colorOf(List<DebugTint.Drawn> drawn, Predicate<String> text) {
        return drawn.stream().filter(d -> text.test(d.text())).findFirst().map(DebugTint.Drawn::argb)
                .orElseThrow(() -> new AssertionError("Check failed: no such line in " + texts(drawn)));
    }

    private static boolean hasColor(List<DebugTint.Drawn> drawn, int rgb) {
        return drawn.stream().anyMatch(d -> d.argb() == argb(rgb));
    }

    private static List<String> colorsOf(List<DebugTint.Drawn> drawn) {
        return drawn.stream().map(d -> d.text() + "=" + Integer.toHexString(d.argb())).toList();
    }

    private static int argb(int rgb) {
        return 0xFF000000 | rgb;
    }

    private static String hex(int rgb) {
        return String.format(java.util.Locale.ROOT, "#%06X", rgb);
    }

    private void overlay(boolean open) {
        ctx.runOnClient(mc -> TestEra.debugOverlay(mc, open));
        ctx.waitTicks(2);
    }

    private void setEnabled(boolean enabled) {
        setFeature(ED, enabled);
    }

    private void setFeature(String id, boolean enabled) {
        on(core -> core.saveAndApply(Map.of(id, core.choices().get(id).withEnabled(enabled))));
        on(core -> check(core.lifecycle().state(id) == (enabled ? FeatureState.ACTIVE : FeatureState.INACTIVE),
                id + " state"));
        ctx.waitTicks(2);
    }

    private void setColor(String entry, int rgb) {
        var colors = new HashMap<String, Integer>(customColors());
        colors.put(entry, rgb);
        setColors(colors);
    }

    private void setColors(Map<String, Integer> colors) {
        var value = new HashMap<String, Map<String, Object>>();
        colors.forEach((k, v) -> value.put(k, Map.of("rgb", v)));
        on(core -> {
            var choice = core.choices().get(ED);
            core.saveAndApply(Map.of(ED, choice.withSettings(choice.settings().with("colors", Map.copyOf(value)))));
        });
        ctx.waitTicks(2);
    }

    /**
     * ED2.1: the Food HUD's F3 line is the Unified metric food_hud: drawn once, Overlay by default, with its own
     * mode and color independent of the entity count, and no row on the vanilla F3 + F6 screen.
     */
    private void foodMetric() {
        check(ctx.computeOnClient(mc -> !TestEra.debugEntryRegistered(
                net.minecraft.resources.Identifier.fromNamespaceAndPath("qol_unified", "food_hud"))),
                "no vanilla F3 + F6 entry for the food line");
        setMetrics(Map.of());
        overlay(true);
        check(foodLines(frame()) == 1, "food line drawn once with the overlay: " + texts(frame()));
        check(colorOf(frame(), l -> l.startsWith("Food: ")) == VANILLA, "food line default color");
        overlay(false);
        check(foodLines(frame()) == 0, "food line hidden with the overlay closed");
        setMetrics(Map.of(FOOD, Map.of("mode", "always", "rgb", CUSTOM), METRIC, Map.of("mode", "off", "rgb",
                DebugPalette.ENTITIES)));
        check(foodLines(frame()) == 1, "food Always: drawn with the overlay closed, once");
        check(colorOf(frame(), l -> l.startsWith("Food: ")) == argb(CUSTOM), "food metric color");
        check(metricLines(frame()) == 0, "entity count Off independently");
        shot("15b-food-metric-always");
        setMetrics(Map.of(FOOD, Map.of("mode", "off", "rgb", CUSTOM)));
        overlay(true);
        check(foodLines(frame()) == 0, "food Off");
        check(metricLines(frame()) == 2, "entity count (Overlay by default) still drawn");
        setFeature("food_hud", false);
        setMetrics(Map.of());
        check(foodLines(frame()) == 0, "no food line while the Food HUD is off");
        setFeature("food_hud", true);
        check(foodLines(frame()) == 1, "food line back with the Food HUD");
        overlay(false);
        setMetric("always", null);
    }

    private static int foodLines(List<DebugTint.Drawn> drawn) {
        return (int) drawn.stream().filter(d -> d.text().startsWith("Food: ")).count();
    }

    private void typeSearch(String text) {
        ctx.runOnClient(mc -> {
            var screen = ClientEra.screen(mc);
            var box = (EditBox) screen.children().stream().filter(EditBox.class::isInstance).findFirst()
                    .orElseThrow();
            screen.setFocused(box);
            box.setValue(text);
        });
        ctx.waitTicks(2);
    }

    private void setMetrics(Map<String, Map<String, Object>> value) {
        on(core -> {
            var choice = core.choices().get(ED);
            core.saveAndApply(Map.of(ED, choice.withSettings(choice.settings().with("metrics", Map.copyOf(value)))));
        });
        ctx.waitTicks(2);
    }

    /** {@code rgb} null keeps the metric's default color. */
    private void setMetric(String mode, Integer rgb) {
        on(core -> {
            var choice = core.choices().get(ED);
            var value = Map.of(METRIC, Map.<String, Object>of("mode", mode, "rgb",
                    rgb == null ? DebugPalette.ENTITIES : rgb));
            core.saveAndApply(Map.of(ED, choice.withSettings(choice.settings().with("metrics", value))));
        });
        ctx.waitTicks(2);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Integer> customColors() {
        return ctx.computeOnClient(mc -> {
            var colors = (Map<String, Map<String, Object>>) QolUnifiedClient.core().choices().get(ED).settings()
                    .get("colors");
            var out = new HashMap<String, Integer>();
            colors.forEach((k, v) -> out.put(k, (Integer) v.get("rgb")));
            return out;
        });
    }

    @SuppressWarnings("unchecked")
    private String metricMode() {
        return ctx.computeOnClient(mc -> {
            var metrics = (Map<String, Map<String, Object>>) QolUnifiedClient.core().choices().get(ED).settings()
                    .get("metrics");
            var entry = metrics.get(METRIC);
            return entry == null ? "overlay" : (String) entry.get("mode"); // ED2.1: Overlay by default
        });
    }

    private String searchText() {
        return ctx.computeOnClient(mc -> {
            var boxes = new ArrayList<EditBox>();
            visit(ClientEra.screen(mc), w -> {
                if (w instanceof EditBox b) {
                    boxes.add(b);
                }
            });
            return boxes.getFirst().getValue();
        });
    }

    private int optionRows() {
        return ctx.computeOnClient(mc -> EraDebugOptions.list((DebugOptionsScreen) ClientEra.screen(mc)).children().size());
    }

    private void scrollPanelToEnd() {
        ctx.runOnClient(mc -> visitListeners(ClientEra.screen(mc), l -> {
            if (l instanceof AbstractScrollArea area) {
                area.setScrollAmount(area.maxScrollAmount());
            }
        }));
        ctx.waitTicks(3);
    }

    private boolean textOnScreen(String key) {
        return ctx.computeOnClient(mc -> ClientEra.screen(mc) != null && ClientEra.screen(mc).children().stream()
                .anyMatch(c -> String.valueOf(c).contains(key)));
    }

    private boolean widgetExists(String key) {
        return widgetMatches(w -> w.getMessage().getContents() instanceof TranslatableContents t
                && t.getKey().equals(key));
    }

    private boolean widgetMatches(Predicate<AbstractWidget> match) {
        return ctx.computeOnClient(mc -> {
            var found = new ArrayList<AbstractWidget>();
            visit(ClientEra.screen(mc), w -> {
                if (match.test(w)) {
                    found.add(w);
                }
            });
            return !found.isEmpty();
        });
    }

    /**
     * Clicks a mode button of the entity-count metric row: the row is found by its "In Overlay" button, the only
     * one in the panel, so a boolean setting's Off button elsewhere is never clicked.
     */
    private void clickMetricMode(String key) {
        scrollPanelToEnd();
        int rowY = ctx.computeOnClient(mc -> {
            var found = new ArrayList<AbstractWidget>();
            visit(ClientEra.screen(mc), w -> {
                if (w.getMessage().getContents() instanceof TranslatableContents t
                        && t.getKey().equals("debug.entry.overlay")) {
                    found.add(w);
                }
            });
            return found.getFirst().getY();
        });
        clickWidget(w -> w.getY() == rowY && w.getMessage().getContents() instanceof TranslatableContents t
                && t.getKey().equals(key));
    }

    private void clickButton(String key) {
        clickWidget(w -> w.isActive() && w.getMessage().getContents() instanceof TranslatableContents t
                && t.getKey().equals(key));
    }

    /** Clicks the first visible, active widget that matches, like a player. */
    private void clickWidget(Predicate<AbstractWidget> match) {
        ctx.waitTicks(2);
        double[] position = ctx.computeOnClient(mc -> {
            var found = new ArrayList<AbstractWidget>();
            visit(ClientEra.screen(mc), w -> {
                if (match.test(w) && unified.qol.core.era.EraWidgets.visible(w) && w.isActive()) {
                    found.add(w);
                }
            });
            if (found.isEmpty()) {
                return null;
            }
            AbstractWidget w = found.getFirst();
            int scale = mc.getWindow().getGuiScale();
            return new double[] {(w.getX() + w.getWidth() / 2.0) * scale, (w.getY() + w.getHeight() / 2.0) * scale};
        });
        check(position != null, "no widget to click on " + ctx.computeOnClient(mc -> String.valueOf(ClientEra.screen(mc))));
        ctx.getInput().setCursorPos(position[0], position[1]);
        ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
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

    private static byte[] debugProfile() {
        Path file = FabricLoader.getInstance().getGameDir().resolve("debug-profile.json");
        try {
            return Files.exists(file) ? Files.readAllBytes(file) : new byte[0];
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static void visit(GuiEventListener listener, Consumer<AbstractWidget> action) {
        visitListeners(listener, l -> {
            if (l instanceof AbstractWidget widget) {
                action.accept(widget);
            }
        });
    }

    private static void visitListeners(GuiEventListener listener, Consumer<GuiEventListener> action) {
        if (listener == null) {
            return;
        }
        action.accept(listener);
        if (listener instanceof ContainerEventHandler container) {
            for (GuiEventListener child : List.copyOf(container.children())) {
                visitListeners(child, action);
            }
        }
    }

    private void on(Consumer<CoreRuntime> action) {
        ctx.runOnClient(mc -> action.accept(QolUnifiedClient.core()));
    }

    private void shot(String name) {
        ctx.runOnClient(mc -> ClientEra.toasts(mc).clear());
        ctx.waitTicks(2);
        ctx.takeScreenshot("enhanceddebug-" + name);
        LOGGER.info("Enhanced Debug screenshot {}", name);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Check failed: " + message);
        }
    }

    @SuppressWarnings("unused")
    private static String utf8(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
