package unified.qol.dev;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.debug.DebugOptionsScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import unified.client.era.ClientEra;
import unified.qol.core.color.ColorPickerScreen;
import unified.qol.core.color.ColorSwatch;
import unified.qol.core.era.EraDebugOptions;
import unified.qol.feature.enhanceddebug.DebugPalette;
import unified.test.era.TestEra;

/**
 * The part of {@link EnhancedDebugGameTest} on Minecraft's own F3 entries: another mod's entry, the F3 + F6 swatches and
 * the color picker opened from them. A target without that screen has its own version of this class.
 */
final class DebugEntryChecks {
    /** Whether other mods can register F3 entries. */
    static final boolean THIRD_PARTY_ENTRIES = true;
    private static final int CUSTOM = EnhancedDebugGameTest.CUSTOM;
    private static final Identifier THIRD_PARTY = EnhancedDebugGameTest.THIRD_PARTY;
    private static final String THIRD_PARTY_LINE = EnhancedDebugGameTest.THIRD_PARTY_LINE;

    private final EnhancedDebugGameTest test;
    private final ClientGameTestContext ctx;

    DebugEntryChecks(EnhancedDebugGameTest test) {
        this.test = test;
        this.ctx = test.ctx;
    }

    /** A debug entry of another mod: its own namespace, no palette color; registered by {@link DevFixtures}. */
    static void registerThirdParty() {
        unified.test.era.TestEra.registerDebugEntry(THIRD_PARTY, new DebugScreenEntry() {
            @Override
            public void display(DebugScreenDisplayer displayer, Level level, LevelChunk clientChunk,
                    LevelChunk serverChunk) {
                unified.qol.core.era.EraDebug.debugLine(displayer, THIRD_PARTY_LINE);
            }
        });
    }

    void run() {
        test.overlay(true);
        ctx.setScreen(DebugOptionsScreen::new);
        ctx.waitForScreen(DebugOptionsScreen.class);
        ctx.waitTicks(3);
        List<String> swatches = ctx.computeOnClient(mc -> {
            var names = new ArrayList<String>();
            EnhancedDebugGameTest.visit(ClientEra.screen(mc), w -> {
                if (w instanceof ColorSwatch s) {
                    names.add(s.getMessage().getString());
                }
            });
            return names;
        });
        EnhancedDebugGameTest.check(swatches.stream().anyMatch(s -> s.startsWith("Color of fps:")), "fps has a swatch " + swatches);
        EnhancedDebugGameTest.check(swatches.stream().anyMatch(s -> s.startsWith("Color of sample_line:")), "third-party swatch");
        EnhancedDebugGameTest.check(swatches.stream().noneMatch(s -> s.contains("chunk_borders") || s.contains("entity_hitboxes")),
                "renderer toggles have no swatch");
        EnhancedDebugGameTest.check(swatches.stream().anyMatch(s -> s.equals("Color of fps: " + EnhancedDebugGameTest.hex(DebugPalette.PERFORMANCE))),
                "fps swatch shows the palette color");
        test.shot("04-f3f6-swatches");
        layoutAtGuiScales();

        // Search, then the picker: custom hex, Done; the search is shown again afterwards.
        ctx.getInput().typeChars("fps");
        ctx.waitTicks(3);
        int rows = optionRows();
        test.clickWidget(w -> w instanceof ColorSwatch s && s.getMessage().getString().startsWith("Color of fps:"));
        ctx.waitForScreen(ColorPickerScreen.class);
        test.clickWidget(w -> w instanceof EditBox);
        ctx.getInput().pressKey(InputConstants.KEY_END);
        for (int i = 0; i < 8; i++) {
            ctx.getInput().pressKey(InputConstants.KEY_BACKSPACE);
        }
        ctx.getInput().typeChars("#55ffff");
        ctx.waitTicks(3);
        String hexText = test.searchText();
        int preview = EnhancedDebugGameTest.colorOf(test.frame(), l -> l.contains(" fps T: "));
        EnhancedDebugGameTest.check(preview == EnhancedDebugGameTest.argb(CUSTOM), "live preview behind the picker: field " + hexText + " drawn "
                + Integer.toHexString(preview));
        EnhancedDebugGameTest.check(test.customColors().isEmpty(), "nothing saved before Done");
        test.shot("05-picker");
        test.clickButton("gui.done");
        ctx.waitForScreen(DebugOptionsScreen.class);
        EnhancedDebugGameTest.check(Integer.valueOf(CUSTOM).equals(test.customColors().get("minecraft:fps")), "Done saves the color");
        EnhancedDebugGameTest.check(test.searchText().equals("fps") && optionRows() == rows, "search kept after the picker");
        EnhancedDebugGameTest.check(EnhancedDebugGameTest.colorOf(test.frame(), l -> l.contains(" fps T: ")) == EnhancedDebugGameTest.argb(CUSTOM), "saved color drawn");
        test.shot("06-f3f6-custom");

        // Cancel keeps the saved color; Reset forgets it.
        test.clickWidget(w -> w instanceof ColorSwatch s && s.getMessage().getString().startsWith("Color of fps:"));
        ctx.waitForScreen(ColorPickerScreen.class);
        test.clickWidget(w -> w instanceof ColorSwatch s && s.getMessage().getString().startsWith("Color of Preset color 9:"));
        test.clickButton("gui.cancel");
        ctx.waitForScreen(DebugOptionsScreen.class);
        EnhancedDebugGameTest.check(Integer.valueOf(CUSTOM).equals(test.customColors().get("minecraft:fps")), "Cancel keeps the color");
        EnhancedDebugGameTest.check(EnhancedDebugGameTest.colorOf(test.frame(), l -> l.contains(" fps T: ")) == EnhancedDebugGameTest.argb(CUSTOM), "no preview after Cancel");
        test.clickWidget(w -> w instanceof ColorSwatch s && s.getMessage().getString().startsWith("Color of fps:"));
        ctx.waitForScreen(ColorPickerScreen.class);
        test.clickButton(ColorPickerScreen.RESET);
        ctx.waitForScreen(DebugOptionsScreen.class);
        EnhancedDebugGameTest.check(!test.customColors().containsKey("minecraft:fps"), "Reset forgets the color");
        EnhancedDebugGameTest.check(EnhancedDebugGameTest.colorOf(test.frame(), l -> l.contains(" fps T: ")) == EnhancedDebugGameTest.argb(DebugPalette.PERFORMANCE), "palette again");

        // Restore palette defaults, after confirmation.
        test.setColors(Map.of("minecraft:fps", CUSTOM, "minecraft:memory", 0xFF6B6B));
        test.clickWidget(w -> w instanceof ColorSwatch s && s.getMessage().getString().startsWith("Color of fps:"));
        ctx.waitForScreen(ColorPickerScreen.class);
        test.clickButton(ColorPickerScreen.RESTORE_ALL);
        ctx.waitForScreen(ConfirmScreen.class);
        test.shot("07-restore-confirm");
        test.clickButton("gui.yes");
        ctx.waitForScreen(DebugOptionsScreen.class);
        EnhancedDebugGameTest.check(test.customColors().isEmpty(), "every custom color removed");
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
                EnhancedDebugGameTest.visit(ClientEra.screen(mc), w -> {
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
            EnhancedDebugGameTest.check(problem == null, String.valueOf(problem));
            if (scale == 1 || scale == 4) {
                test.shot("04b-f3f6-scale-" + scale);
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

    /** Brings the Unified metrics of the Enhanced Statistics page into view: its last section here. */
    void scrollToMetrics() {
        test.scrollPanelToEnd();
    }

    void portuguese() {
        ctx.setScreen(DebugOptionsScreen::new);
        ctx.waitForScreen(DebugOptionsScreen.class);
        ctx.waitTicks(3);
        test.shot("28-pt-br-f3f6");
    }

    /** With Enhanced Debug off. */
    void disabled() {
        ctx.setScreen(DebugOptionsScreen::new);
        ctx.waitForScreen(DebugOptionsScreen.class);
        ctx.waitTicks(3);
        EnhancedDebugGameTest.check(!test.widgetMatches(w -> w instanceof ColorSwatch), "off: no swatches in F3 + F6");
    }

    private int optionRows() {
        return ctx.computeOnClient(mc -> EraDebugOptions.list((DebugOptionsScreen) ClientEra.screen(mc)).children().size());
    }
}
