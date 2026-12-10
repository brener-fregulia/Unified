package unified.qol.feature.effecthud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Effect levels (effect-hud-v1.md §4): amplifier + 1, Roman or Arabic, the whole 26.3 range. */
class EffectLevelsTest {
    /** Canonical subtractive numerals below 400. */
    private static final Pattern CANONICAL = Pattern.compile("^C{0,3}(XC|XL|L?X{0,3})(IX|IV|V?I{0,3})$");

    private static int parse(String roman) {
        Map<Character, Integer> v = Map.of('I', 1, 'V', 5, 'X', 10, 'L', 50, 'C', 100, 'D', 500, 'M', 1000);
        int total = 0;
        for (int i = 0; i < roman.length(); i++) {
            int cur = v.get(roman.charAt(i));
            int next = i + 1 < roman.length() ? v.get(roman.charAt(i + 1)) : 0;
            total += cur < next ? -cur : cur;
        }
        return total;
    }

    @Test
    void briefExamples() {
        Map<Integer, String> roman = Map.of(0, "I", 1, "II", 2, "III", 3, "IV", 4, "V", 9, "X", 49, "L", 99, "C",
                254, "CCLV", 255, "CCLVI");
        roman.forEach((amp, text) -> assertEquals(text, EffectLevels.label(amp, true), "amplifier " + amp));
        Map<Integer, String> arabic = Map.of(0, "1", 1, "2", 4, "5", 9, "10", 99, "100", 254, "255", 255, "256");
        arabic.forEach((amp, text) -> assertEquals(text, EffectLevels.label(amp, false), "amplifier " + amp));
    }

    @Test
    void subtractiveCases() {
        Map<Integer, String> cases = Map.ofEntries(Map.entry(4, "IV"), Map.entry(9, "IX"), Map.entry(14, "XIV"),
                Map.entry(19, "XIX"), Map.entry(40, "XL"), Map.entry(44, "XLIV"), Map.entry(49, "XLIX"),
                Map.entry(90, "XC"), Map.entry(94, "XCIV"), Map.entry(99, "XCIX"), Map.entry(188, "CLXXXVIII"),
                Map.entry(199, "CXCIX"), Map.entry(249, "CCXLIX"), Map.entry(400, "CD"), Map.entry(900, "CM"),
                Map.entry(1994, "MCMXCIV"), Map.entry(3999, "MMMCMXCIX"));
        cases.forEach((n, text) -> assertEquals(text, EffectLevels.roman(n), "" + n));
    }

    @Test
    void everyLevelFrom1To256InBothFormats() {
        Set<String> seen = new HashSet<>();
        for (int amplifier = 0; amplifier <= 255; amplifier++) {
            int level = amplifier + 1;
            assertEquals(level, EffectLevels.level(amplifier));
            String roman = EffectLevels.label(amplifier, true);
            assertTrue(CANONICAL.matcher(roman).matches(), roman + " is canonical");
            assertEquals(level, parse(roman), roman);
            assertTrue(seen.add(roman), "unique " + roman);
            assertEquals(Integer.toString(level), EffectLevels.label(amplifier, false));
        }
    }

    @Test
    void amplifiersOutsideTheRangeAreClampedLikeMinecraft() {
        assertEquals(1, EffectLevels.level(-5));
        assertEquals(256, EffectLevels.level(300));
        assertEquals("CCLVI", EffectLevels.label(1000, true));
    }

    @Test
    void romanRejectsValuesItCannotWrite() {
        assertThrows(IllegalArgumentException.class, () -> EffectLevels.roman(0));
        assertThrows(IllegalArgumentException.class, () -> EffectLevels.roman(4000));
    }
}
