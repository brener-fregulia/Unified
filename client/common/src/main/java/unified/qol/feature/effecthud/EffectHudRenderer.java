package unified.qol.feature.effecthud;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;
import net.minecraft.world.effect.MobEffectInstance;
import unified.qol.core.SettingsSnapshot;

/**
 * Draws Effect HUD's additions on one vanilla effect panel (effect-hud-v1.md §3–§5), right after vanilla drew its icon
 * ({@code HudEraMixin}): only panels vanilla shows, at vanilla's position, after its background and icon. Nothing
 * of vanilla's is moved, hidden or redrawn.
 *
 * <p>Panel geometry (the 24 × 24 {@code hud/effect_background} sprite): border rows and columns 0–1 and 22–23, the
 * 18 × 18 icon at 3–20. The bar uses row 21, columns 3–20: inside the border, under the icon. The level is drawn in
 * the top-right corner, within columns 2–21.
 */
public final class EffectHudRenderer {
    /** Elapsed part and track: darker than the panel's 0x212121 interior. */
    static final int TRACK = 0xFF0B0B0B;
    /** Remaining part: a neutral light grey. */
    static final int REMAINING = 0xFFD2D2D2;
    /** Infinite effects: a full bar, dashed (2 lit, 1 dim), so it never reads as a countdown. */
    static final int INFINITE_DIM = 0xFF5A5A5A;
    static final int BAR_X = 3;
    static final int BAR_Y = 21;
    static final int BAR_WIDTH = 18;
    /** The level's area: from column 2 to column 21 (20 px), top row 2. */
    static final int LEVEL_RIGHT = 22;
    static final int LEVEL_TOP = 2;
    static final int LEVEL_MAX_WIDTH = 20;
    static final int LEVEL_COLOR = 0xFFFFFFFF;
    /** {@link #drawBar(GuiGraphicsExtractor, float, int, int)}'s marker for an infinite effect. */
    static final float INFINITE = -1f;

    /** What one panel got: its level label ({@code null} if hidden) and lit bar pixels (-1 infinite, -2 no bar). */
    public record Drawn(String label, int lit, boolean warning) {
    }

    private static long decorated;
    private static final Map<Object, Drawn> drawn = new HashMap<>();

    private EffectHudRenderer() {
    }

    /** @param x the panel's left edge, {@code y} its top edge */
    public static void decorate(GuiGraphicsExtractor g, MobEffectInstance instance, int x, int y) {
        SettingsSnapshot settings = EffectHudFeature.activeSettings();
        if (settings == null) {
            return;
        }
        int lit = -2;
        if (settings.getBoolean(EffectHudSettings.SHOW_DURATION_BAR)) {
            lit = drawBar(g, instance, x, y);
        }
        String label = null;
        if (settings.getBoolean(EffectHudSettings.SHOW_EFFECT_LEVEL)) {
            label = EffectLevels.label(instance.getAmplifier(),
                    settings.getBoolean(EffectHudSettings.USE_ROMAN_NUMERALS));
            drawLevel(g, label, x, y);
        }
        boolean warning = drawWarning(g, settings, instance.getDuration(), x, y);
        decorated++;
        drawn.put(instance.getEffect(), new Drawn(label, lit, warning));
    }

    static boolean expiring(int ticks) {
        return ticks > 0 && ticks < 100;
    }

    static int warningColor(long millis) {
        double phase = (millis % 1000L) * (2 * Math.PI / 1000);
        int alpha = 136 - (int) Math.round(64 * Math.cos(phase));
        return (alpha << 24) | 0xFF3838;
    }

    /** Only the opacity uses elapsed time. Eligibility follows the current effect, independent of its bar. */
    static boolean drawWarning(GuiGraphicsExtractor g, SettingsSnapshot settings, int ticks, int x, int y) {
        if (!expiring(ticks) || !settings.getBoolean(EffectHudSettings.EXPIRATION_WARNING)) {
            return false;
        }
        g.outline(x, y, 24, 24, warningColor(Util.getMillis()));
        return true;
    }

    private static int drawBar(GuiGraphicsExtractor g, MobEffectInstance instance, int x, int y) {
        int duration = instance.getDuration();
        if (EffectDurationTracker.isInfinite(duration)) {
            return drawBar(g, INFINITE, x, y);
        }
        return drawBar(g, EffectHudState.TRACKER.remaining(instance.getEffect(), duration, instance.getAmplifier()),
                x, y);
    }

    /** {@code remaining} as a fraction, or {@link #INFINITE}; also used by the settings comparison. */
    static int drawBar(GuiGraphicsExtractor g, float remaining, int x, int y) {
        int left = x + BAR_X;
        int top = y + BAR_Y;
        g.fill(left, top, left + BAR_WIDTH, top + 1, TRACK);
        if (remaining == INFINITE) {
            for (int i = 0; i < BAR_WIDTH; i++) {
                g.fill(left + i, top, left + i + 1, top + 1, i % 3 == 2 ? INFINITE_DIM : REMAINING);
            }
            return -1;
        }
        int lit = litWidth(remaining);
        if (lit > 0) {
            g.fill(left, top, left + lit, top + 1, REMAINING);
        }
        return lit;
    }

    /** Lit pixels for a remaining fraction: at least one while any time remains, all of them only when full. */
    static int litWidth(float remaining) {
        if (!(remaining > 0f)) {
            return 0;
        }
        return Math.clamp((int) Math.ceil(remaining * BAR_WIDTH), 1, BAR_WIDTH);
    }

    static void drawLevel(GuiGraphicsExtractor g, String label, int x, int y) {
        Font font = Minecraft.getInstance().font;
        int width = inkWidth(font, label);
        float scale = scale(width);
        g.pose().pushMatrix();
        g.pose().translate(x + LEVEL_RIGHT - width * scale, y + LEVEL_TOP);
        g.pose().scale(scale, scale);
        g.text(font, label, 0, 0, LEVEL_COLOR, true);
        g.pose().popMatrix();
    }

    /** The label's drawn width: the font's advance minus the trailing spacing. */
    static int inkWidth(Font font, String label) {
        return Math.max(1, font.width(label) - 1);
    }

    /** Full size when it fits the level area, otherwise shrunk to fit it; never cut off. */
    static float scale(int inkWidth) {
        return inkWidth <= LEVEL_MAX_WIDTH ? 1f : (float) LEVEL_MAX_WIDTH / inkWidth;
    }

    /** Panels decorated so far; for development game tests. */
    public static long decorated() {
        return decorated;
    }

    /** The tracked baseline of an effect (game tests). */
    public static int baseline(Object effect) {
        return EffectHudState.TRACKER.baseline(effect);
    }

    /** Effects tracked now (game tests). */
    public static int tracked() {
        return EffectHudState.TRACKER.size();
    }

    /** What each effect's panel got since {@link #resetDrawn()}; for development game tests. Client thread only. */
    public static Map<Object, Drawn> drawn() {
        return Map.copyOf(drawn);
    }

    public static void resetDrawn() {
        drawn.clear();
    }
}
