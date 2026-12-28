package unified.qol.dev;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.contents.TranslatableContents;
import unified.client.era.ClientEra;
import unified.qol.core.color.ColorPickerScreen;
import unified.qol.core.color.ColorSwatch;
import unified.qol.core.debug.DebugMetrics;
import unified.qol.core.debug.DebugTint;
import unified.qol.feature.enhanceddebug.DebugPalette;
import unified.qol.ui.screen.QolWorkspace;
import unified.settings.ui.UnifiedSettingsScreen;

/**
 * The part of {@link EnhancedDebugGameTest} on Minecraft's own F3 lines before 1.21.9, which has no F3 + F6 screen and
 * no entries of other mods: every kind of line that is on screen has its color, and the Enhanced Statistics page of
 * Unified Settings chooses, resets and saves them.
 */
final class DebugEntryChecks {
    static final boolean THIRD_PARTY_ENTRIES = false;
    private static final String STATISTICS = "enhanced_statistics";
    private static final String FPS = "minecraft:fps";

    private final EnhancedDebugGameTest test;
    private final ClientGameTestContext ctx;

    DebugEntryChecks(EnhancedDebugGameTest test) {
        this.test = test;
        this.ctx = test.ctx;
    }

    static void registerThirdParty() {
        // Nothing to register with.
    }

    void run() {
        everyKindOfLine();
        settings();
    }

    /** Each entry with its own test color: the lines vanilla shows in a new world get exactly theirs. */
    private void everyKindOfLine() {
        test.overlay(true);
        var colors = new java.util.HashMap<String, Integer>();
        List<String> ids = ctx.computeOnClient(mc -> DebugMetrics.entryColors().stream()
                .map(DebugMetrics.EntryColor::id).toList());
        for (int i = 0; i < ids.size(); i++) {
            colors.put(ids.get(i), 0x101010 + i * 0x050301);
        }
        test.setColors(colors);
        List<DebugTint.Drawn> drawn = test.frame();
        expect(drawn, "Minecraft ", colors, "game_version");
        expect(drawn, "Integrated server @ ", colors, "tps");
        expect(drawn, "C: ", colors, "chunk_render_stats");
        expect(drawn, "E: ", colors, "entity_render_stats");
        expect(drawn, "P: ", colors, "particle_render_stats");
        expect(drawn, "XYZ: ", colors, "player_position");
        expect(drawn, "Facing: ", colors, "player_position");
        expect(drawn, "Client Light: ", colors, "light_levels");
        expect(drawn, "CH ", colors, "heightmap");
        expect(drawn, "Biome: ", colors, "biome");
        expect(drawn, "Sounds: ", colors, "sound_mood");
        expect(drawn, "Mem: ", colors, "memory");
        expect(drawn, "Java: ", colors, "system_specs");
        expect(drawn, "CPU: ", colors, "system_specs");
        test.shot("04-f3-every-entry");
        test.setColors(Map.of());
    }

    private static void expect(List<DebugTint.Drawn> drawn, String start, Map<String, Integer> colors, String entry) {
        int color = EnhancedDebugGameTest.colorOf(drawn, line -> line.startsWith(start));
        EnhancedDebugGameTest.check(color == EnhancedDebugGameTest.argb(colors.get("minecraft:" + entry)),
                "'" + start + "' has the color of " + entry + ": " + Integer.toHexString(color));
    }

    /** The F3 text colors of the Enhanced Statistics page: found by search, custom, Cancel and Reset. */
    private void settings() {
        open();
        String name = ctx.computeOnClient(mc -> net.minecraft.client.resources.language.I18n.get(
                "qol_unified.debug_entry.fps"));
        test.typeSearch(name);
        EnhancedDebugGameTest.check(STATISTICS.equals(ctx.computeOnClient(mc -> ((UnifiedSettingsScreen)
                ClientEra.screen(mc)).navigation().selected())), "search '" + name + "' finds the F3 text colors");
        ctx.setScreen(() -> null);
        open();
        String first = "Color of " + name + ":";
        scrollTo(w -> w instanceof ColorSwatch && w.getMessage().getString().startsWith(first));
        EnhancedDebugGameTest.check(test.widgetMatches(w -> w instanceof ColorSwatch
                && w.getMessage().getString().startsWith(first)), "a color for the fps line");
        test.shot("04-settings-entry-colors");

        choose(name);
        test.clickWidget(w -> w instanceof EditBox);
        ctx.getInput().pressKey(InputConstants.KEY_END);
        for (int i = 0; i < 8; i++) {
            ctx.getInput().pressKey(InputConstants.KEY_BACKSPACE);
        }
        ctx.getInput().typeChars("#55ffff");
        ctx.waitTicks(3);
        test.shot("05-picker");
        test.clickButton("gui.done");
        ctx.waitForScreen(UnifiedSettingsScreen.class);
        EnhancedDebugGameTest.check(Integer.valueOf(EnhancedDebugGameTest.CUSTOM).equals(test.customColors().get(FPS)),
                "Done saves the color " + test.customColors());
        choose(name);
        test.clickButton("gui.cancel");
        ctx.waitForScreen(UnifiedSettingsScreen.class);
        EnhancedDebugGameTest.check(test.customColors().containsKey(FPS), "Cancel keeps the color");
        ctx.setScreen(() -> null);
        test.overlay(true);
        EnhancedDebugGameTest.check(fps() == EnhancedDebugGameTest.argb(EnhancedDebugGameTest.CUSTOM),
                "saved color drawn");
        open();
        choose(name);
        test.clickButton(ColorPickerScreen.RESET);
        ctx.waitForScreen(UnifiedSettingsScreen.class);
        EnhancedDebugGameTest.check(!test.customColors().containsKey(FPS), "Reset forgets the color");
        ctx.setScreen(() -> null);
        EnhancedDebugGameTest.check(fps() == EnhancedDebugGameTest.argb(DebugPalette.PERFORMANCE), "palette again");
    }

    private int fps() {
        return EnhancedDebugGameTest.colorOf(test.frame(), line -> line.contains(" fps T: "));
    }

    private void open() {
        ctx.setScreen(() -> QolWorkspace.open(new TitleScreen(), STATISTICS));
        ctx.waitForScreen(UnifiedSettingsScreen.class);
        test.scrollPanelToEnd();
        ctx.waitTicks(3);
    }

    /** Scrolls the panel to a widget's row; a row out of view has no place of its own yet in this release. */
    private void scrollTo(Predicate<AbstractWidget> match) {
        ctx.runOnClient(mc -> EnhancedDebugGameTest.visitListeners(ClientEra.screen(mc), listener -> {
            if (listener instanceof AbstractSelectionList<?> list) {
                for (int i = 0; i < list.children().size(); i++) {
                    boolean[] found = {false};
                    EnhancedDebugGameTest.visit((GuiEventListener) list.children().get(i),
                            w -> found[0] |= match.test(w));
                    if (found[0]) {
                        list.setScrollAmount(list.scrollAmount() + list.getRowTop(i) - list.getY()
                                - list.getHeight() / 2.0);
                    }
                }
            }
        }));
        ctx.waitTicks(3);
    }

    /** Scrolls to the line's color and opens its picker, as a player would. */
    private void choose(String name) {
        String swatch = "Color of " + name + ":";
        scrollTo(w -> w instanceof ColorSwatch && w.getMessage().getString().startsWith(swatch));
        test.clickWidget(w -> w instanceof ColorSwatch && w.getMessage().getString().startsWith(swatch));
        ctx.waitForScreen(ColorPickerScreen.class);
    }

    /** Brings the Unified metrics of the Enhanced Statistics page into view: the F3 text colors come after them. */
    void scrollToMetrics() {
        scrollTo(w -> w.getMessage().getContents() instanceof TranslatableContents t
                && t.getKey().equals("debug.entry.overlay"));
    }

    void portuguese() {
        // The Enhanced Statistics page, already captured, is where the colors are.
    }

    /** With Enhanced Debug off. */
    void disabled() {
        // No other screen belongs to it here.
    }
}
