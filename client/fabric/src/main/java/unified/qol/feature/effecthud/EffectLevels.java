package unified.qol.feature.effecthud;

/**
 * Effect levels as Effect HUD shows them (effect-hud-v1.md §4). Minecraft-free. An effect's level is its amplifier plus
 * one; Minecraft 26.3 clamps amplifiers to 0–255 ({@code MobEffectInstance.MAX_AMPLIFIER}, the {@code /effect}
 * argument range), so levels run from 1 to 256.
 */
public final class EffectLevels {
    public static final int MIN_AMPLIFIER = 0;
    public static final int MAX_AMPLIFIER = 255;

    private static final int[] VALUES = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
    private static final String[] SYMBOLS = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};

    private EffectLevels() {
    }

    /** The level shown for {@code amplifier}, clamped to 0–255 as Minecraft does. */
    public static int level(int amplifier) {
        return Math.clamp(amplifier, MIN_AMPLIFIER, MAX_AMPLIFIER) + 1;
    }

    /** Conventional subtractive Roman numerals, 1 to 3999. */
    public static String roman(int value) {
        if (value < 1 || value > 3999) {
            throw new IllegalArgumentException("Roman numerals cover 1 to 3999, not " + value);
        }
        StringBuilder out = new StringBuilder();
        int rest = value;
        for (int i = 0; i < VALUES.length; i++) {
            while (rest >= VALUES[i]) {
                out.append(SYMBOLS[i]);
                rest -= VALUES[i];
            }
        }
        return out.toString();
    }

    /** The label for {@code amplifier}: Roman ({@code II}) or Arabic ({@code 2}) numerals. */
    public static String label(int amplifier, boolean roman) {
        int level = level(amplifier);
        return roman ? roman(level) : Integer.toString(level);
    }
}
