package unified.qol.core.text;

/**
 * Conventional subtractive Roman numerals (I, IV, IX, XL, XC, CD, CM), shared by features that show levels: Effect
 * HUD and Enhanced Item Tooltip. Minecraft-free. Effect levels run 1–256 and enchantment levels 1–255 in Minecraft
 * 26.3, well inside the 1–3999 that standard numerals cover; anything outside falls back to Arabic digits, so the
 * output is always bounded (at most 15 characters) and never truncated.
 */
public final class RomanNumerals {
    public static final int MIN = 1;
    public static final int MAX = 3999;

    private static final int[] VALUES = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
    private static final String[] SYMBOLS = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};

    private RomanNumerals() {
    }

    /** Roman numerals for 1 to 3999; other values are rejected. */
    public static String roman(int value) {
        if (value < MIN || value > MAX) {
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

    /** {@code value} in Roman numerals when asked and representable (1–3999), otherwise in Arabic digits. */
    public static String format(int value, boolean roman) {
        return roman && value >= MIN && value <= MAX ? roman(value) : Integer.toString(value);
    }
}
