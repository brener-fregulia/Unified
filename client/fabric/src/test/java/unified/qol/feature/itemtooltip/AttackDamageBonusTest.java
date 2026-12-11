package unified.qol.feature.itemtooltip;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import unified.qol.feature.itemtooltip.AttackDamageBonus.Kind;
import unified.qol.feature.itemtooltip.AttackDamageBonus.Step;

/**
 * enhanced-item-tooltip-v1.md §10: the attack damage line's arithmetic. The steps are what {@link EnchantmentDamage}
 * reads from definitions (checked against the real registry by the game test); Sharpness is 1 + 0.5 per level above
 * the first in vanilla's own definition.
 */
class AttackDamageBonusTest {
    /** Vanilla's {@code ItemAttributeModifiers.ATTRIBUTE_MODIFIER_FORMAT} pattern. */
    private static final DecimalFormat FORMAT = new DecimalFormat("#.##", DecimalFormatSymbols.getInstance(Locale.ROOT));

    private static Step sharpness(int level) {
        return new Step(Kind.ADD, 1f + 0.5f * (level - 1));
    }

    private static String[] parts(float base, List<Step> steps) {
        return AttackDamageBonus.parts(base, AttackDamageBonus.apply(base, steps), FORMAT);
    }

    @Test
    void unenchantedIsUnchanged() {
        assertEquals(8f, AttackDamageBonus.apply(8f, List.of()));
        assertNull(parts(8f, List.of()), "no bonus: vanilla's line");
    }

    @Test
    void netheriteSwordWithSharpnessIv() {
        assertArrayEquals(new String[] {"8", "+ 2.5", "10.5"}, parts(8f, List.of(sharpness(4))));
    }

    @Test
    void sharpnessOneToFive() {
        String[][] expected = {{"7", "+ 1", "8"}, {"7", "+ 1.5", "8.5"}, {"7", "+ 2", "9"}, {"7", "+ 2.5", "9.5"},
                {"7", "+ 3", "10"}};
        for (int level = 1; level <= 5; level++) {
            assertArrayEquals(expected[level - 1], parts(7f, List.of(sharpness(level))), "Sharpness " + level);
        }
    }

    @Test
    void otherWeaponsAndAboveMaximum() {
        assertArrayEquals(new String[] {"9", "+ 3", "12"}, parts(9f, List.of(sharpness(5))), "diamond axe");
        assertArrayEquals(new String[] {"4", "+ 1.5", "5.5"}, parts(4f, List.of(sharpness(2))), "wooden sword");
        assertArrayEquals(new String[] {"7", "+ 5.5", "12.5"}, parts(7f, List.of(sharpness(10))), "Sharpness X");
        assertArrayEquals(new String[] {"7", "+ 128", "135"}, parts(7f, List.of(sharpness(255))), "level 255");
    }

    @Test
    void fractionalValuesKeptAsVanillaFormatsThem() {
        assertArrayEquals(new String[] {"6", "+ 0.5", "6.5"}, parts(6f, List.of(new Step(Kind.ADD, 0.25f),
                new Step(Kind.ADD, 0.25f))));
        assertArrayEquals(new String[] {"8", "+ 0.1", "8.1"}, parts(8f, List.of(new Step(Kind.ADD, 0.1f))));
        assertArrayEquals(new String[] {"8", "+ 0.33", "8.33"}, parts(8f, List.of(new Step(Kind.ADD, 1f / 3))),
                "two decimals, as every vanilla attribute line");
        assertNull(parts(8f, List.of(new Step(Kind.ADD, 0.001f))), "rounds to nothing: vanilla's line");
    }

    @Test
    void stepsRunInOrderOnOneValueLikeTheGame() {
        // Each step works on the running value, never on the base again: no double counting.
        assertEquals(15f, AttackDamageBonus.apply(8f, List.of(new Step(Kind.ADD, 2f), new Step(Kind.MULTIPLY, 1.5f))));
        assertEquals(14f, AttackDamageBonus.apply(8f, List.of(new Step(Kind.MULTIPLY, 1.5f), new Step(Kind.ADD, 2f))));
        assertEquals(10f, AttackDamageBonus.apply(8f, List.of(sharpness(4), sharpness(4), new Step(Kind.SET, 10f))));
        assertEquals(13f, AttackDamageBonus.apply(8f, List.of(sharpness(4), sharpness(4))),
                "two Sharpness effects add twice, as the game does");
        assertArrayEquals(new String[] {"6", "+ 3", "9"}, parts(6f, List.of(new Step(Kind.MULTIPLY, 1.5f))));
    }

    @Test
    void penaltiesAndBrokenValues() {
        assertArrayEquals(new String[] {"8", "- 1", "7"}, parts(8f, List.of(new Step(Kind.ADD, -1f))));
        assertNull(AttackDamageBonus.parts(8f, Float.NaN, FORMAT));
        assertNull(AttackDamageBonus.parts(8f, Float.POSITIVE_INFINITY, FORMAT));
        assertFalse(parts(8f, List.of(sharpness(1)))[1].startsWith("+ -"));
    }
}
