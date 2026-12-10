package unified.qol.feature.effecthud;

import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import unified.qol.core.SettingsSnapshot;
import unified.qol.ui.FeatureComparisons;

/**
 * The settings comparison for Effect HUD (settings-ux-v1.md §8; FR1): three fixed HUD effect panels (Speed II with
 * 60 % of its time left, Strength I with 25 %, Haste III with 90 %), drawn as vanilla does and with the Effect HUD's
 * own bar and level, following the current settings (bar, level, Roman or Arabic numerals). No player is read.
 */
public final class EffectHudComparison implements FeatureComparisons.Comparison {
    private static final Identifier BACKGROUND = Identifier.withDefaultNamespace("hud/effect_background");
    private static final int PANEL = 24;
    private static final int GAP = 4;

    private record Sample(Holder<MobEffect> effect, int amplifier, float remaining) {
    }

    private static final List<Sample> SAMPLES = List.of(new Sample(MobEffects.SPEED, 1, 0.6f),
            new Sample(MobEffects.STRENGTH, 0, 0.25f), new Sample(MobEffects.HASTE, 2, 0.9f));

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
            g.blitSprite(RenderPipelines.GUI_TEXTURED, BACKGROUND, px, y, PANEL, PANEL);
            g.blitSprite(RenderPipelines.GUI_TEXTURED, Hud.getMobEffectSprite(sample.effect()), px + 3, y + 3, 18, 18);
            if (qol) {
                if (settings.getBoolean(EffectHudSettings.SHOW_DURATION_BAR)) {
                    EffectHudRenderer.drawBar(g, sample.remaining(), px, y);
                }
                if (settings.getBoolean(EffectHudSettings.SHOW_EFFECT_LEVEL)) {
                    EffectHudRenderer.drawLevel(g, EffectLevels.label(sample.amplifier(),
                            settings.getBoolean(EffectHudSettings.USE_ROMAN_NUMERALS)), px, y);
                }
            }
            px += PANEL + GAP;
        }
    }
}
