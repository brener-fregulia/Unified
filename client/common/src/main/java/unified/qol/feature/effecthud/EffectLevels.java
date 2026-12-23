package unified.qol.feature.effecthud;

import unified.qol.core.text.RomanNumerals;

/**
 * Effect levels as Effect HUD shows them (effect-hud-v1.md §4). Minecraft-free. An effect's level is its amplifier plus
 * one; Minecraft 26.3 clamps amplifiers to 0–255 ({@code MobEffectInstance.MAX_AMPLIFIER}, the {@code /effect}
 * argument range), so levels run from 1 to 256.
 */
public final class EffectLevels {
    public static final int MIN_AMPLIFIER = 0;
    public static final int MAX_AMPLIFIER = 255;

    private EffectLevels() {
    }

    /** The level shown for {@code amplifier}, clamped to 0–255 as Minecraft does. */
    public static int level(int amplifier) {
        return Math.clamp(amplifier, MIN_AMPLIFIER, MAX_AMPLIFIER) + 1;
    }

    /** Conventional subtractive Roman numerals, 1 to 3999 ({@link RomanNumerals}). */
    public static String roman(int value) {
        return RomanNumerals.roman(value);
    }

    /** The label for {@code amplifier}: Roman ({@code II}) or Arabic ({@code 2}) numerals. */
    public static String label(int amplifier, boolean roman) {
        return RomanNumerals.format(level(amplifier), roman);
    }
}
