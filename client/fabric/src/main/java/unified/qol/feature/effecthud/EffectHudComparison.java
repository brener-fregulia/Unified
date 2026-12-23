package unified.qol.feature.effecthud;

import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import unified.qol.core.era.EraClient;
import unified.qol.core.era.EraGui;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import unified.qol.core.SettingsSnapshot;
import unified.qol.ui.FeatureComparisons;

/**
 * The settings comparison for Effect HUD (settings-ux-v1.md §8; FR1): three 15-second HUD effect panels (Speed II with
 * 60 % of its time left, Strength I with 25 %, Haste III with 90 %), drawn as vanilla does and with the Effect HUD's
 * own bar and level, following the current settings (bar, level, Roman or Arabic numerals). No player is read.
 */
public final class EffectHudComparison implements FeatureComparisons.Comparison {
    private static final Identifier BACKGROUND = Identifier.withDefaultNamespace("hud/effect_background");
    private static final int PANEL = 24;
    private static final int GAP = 4;
    private static final float SAMPLE_DURATION_TICKS = 300f;

    private record Sample(Holder<MobEffect> effect, int amplifier, int ticks) {
    }

    private static final List<Sample> SAMPLES = List.of(new Sample(MobEffects.SPEED, 1, 180),
            new Sample(MobEffects.STRENGTH, 0, 75), new Sample(MobEffects.HASTE, 2, 270));

    public static void register() {
        FeatureComparisons.register(EffectHudSettings.ID, new EffectHudComparison());
    }

    private EffectHudComparison() {
    }

    @Override
    public int width() {
        return SAMPLES.size() * PANEL + (SAMPLES.size() - 1) * GAP;
    }

    @Override
    public int height() {
        return PANEL;
    }

    @Override
    public void draw(GuiGraphicsExtractor g, Font font, int x, int y, boolean qol) {
        SettingsSnapshot active = EffectHudFeature.activeSettings();
        SettingsSnapshot settings = active != null ? active : SettingsSnapshot.defaults(EffectHudSettings.DESCRIPTOR);
        int px = x;
        for (Sample sample : SAMPLES) {
            EraGui.sprite(g, BACKGROUND, px, y, PANEL, PANEL);
            EraGui.sprite(g, EraClient.effectSprite(sample.effect()), px + 3, y + 3, 18, 18);
            if (qol) {
                if (settings.getBoolean(EffectHudSettings.SHOW_DURATION_BAR)) {
                    EffectHudRenderer.drawBar(g, sample.ticks() / SAMPLE_DURATION_TICKS, px, y);
                }
                if (settings.getBoolean(EffectHudSettings.SHOW_EFFECT_LEVEL)) {
                    EffectHudRenderer.drawLevel(g, EffectLevels.label(sample.amplifier(),
                            settings.getBoolean(EffectHudSettings.USE_ROMAN_NUMERALS)), px, y);
                }
                EffectHudRenderer.drawWarning(g, settings, sample.ticks(), px, y);
            }
            px += PANEL + GAP;
        }
    }
}
