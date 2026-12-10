package unified.qol.core.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RomanNumeralsTest {
    @Test
    void knownValues() {
        assertEquals("I", RomanNumerals.roman(1));
        assertEquals("IV", RomanNumerals.roman(4));
        assertEquals("IX", RomanNumerals.roman(9));
        assertEquals("XL", RomanNumerals.roman(40));
        assertEquals("XC", RomanNumerals.roman(90));
        assertEquals("CCLV", RomanNumerals.roman(255));
        assertEquals("CCLVI", RomanNumerals.roman(256));
        assertEquals("MMMDCCCLXXXVIII", RomanNumerals.roman(3888), "the longest: 15 characters");
        assertEquals("MMMCMXCIX", RomanNumerals.roman(3999));
    }

    @Test
    void formatFallsBackToArabicOutsideTheRomanRange() {
        assertEquals("III", RomanNumerals.format(3, true));
        assertEquals("3", RomanNumerals.format(3, false));
        assertEquals("0", RomanNumerals.format(0, true));
        assertEquals("-2", RomanNumerals.format(-2, true));
        assertEquals("4000", RomanNumerals.format(4000, true));
        assertEquals("2147483647", RomanNumerals.format(Integer.MAX_VALUE, true));
        for (int v = 1; v <= 3999; v++) {
            assertTrue(RomanNumerals.format(v, true).length() <= 15, "bounded at " + v);
        }
        assertThrows(IllegalArgumentException.class, () -> RomanNumerals.roman(0));
        assertThrows(IllegalArgumentException.class, () -> RomanNumerals.roman(4000));
    }
}
