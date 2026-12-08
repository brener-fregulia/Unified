package unified.qol.feature.enhancedstats;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Locale;
import org.junit.jupiter.api.Test;

/** Localized numbers and units (Q-ES2), with vanilla's unit thresholds. */
class StatFormatTest {
    private static final StatFormat EN = new StatFormat(Locale.US, (unit, n) -> n + " " + unit);
    private static final StatFormat PT = new StatFormat(StatFormat.locale("pt_br"),
            (unit, n) -> n + " " + (unit.equals("y") ? "a" : unit));

    @Test
    void countsUseTheLanguagesGrouping() {
        assertEquals("1,234,567", EN.count(1_234_567));
        assertEquals("1.234.567", PT.count(1_234_567));
        assertEquals("2,147,483,647", EN.format(StatUnit.COUNT, Integer.MAX_VALUE));
        assertEquals("4,294,967,294", EN.count(2L * Integer.MAX_VALUE), "sums are longs: no overflow");
    }

    @Test
    void timeFollowsVanillaThresholds() {
        assertEquals("0.05 s", EN.time(1));
        assertEquals("30.00 s", EN.time(600)); // half a minute is not "more than half"
        assertEquals("0.51 min", EN.time(612));
        assertEquals("1.50 h", EN.time(108_000));
        assertEquals("3.25 d", EN.time(5_616_000));
        assertEquals("1,00 a", PT.time(20L * 60 * 60 * 24 * 365));
        assertEquals("1,50 h", PT.time(108_000), "decimal comma in pt-BR");
    }

    @Test
    void distanceFollowsVanillaThresholds() {
        assertEquals("50 cm", EN.distance(50));
        assertEquals("0.51 m", EN.distance(51));
        assertEquals("450.00 m", EN.distance(45_000), "up to 0.5 km stays in meters");
        assertEquals("12.34 km", EN.distance(1_234_000));
        assertEquals("21.474,84 km", PT.distance(Integer.MAX_VALUE), "a saturated counter formats fine");
    }

    @Test
    void damageIsExactTenthsOfAHealthPoint() {
        assertEquals("12.5", EN.damage(125));
        assertEquals("0.0", EN.damage(0));
        assertEquals("1.234,5", PT.damage(12_345));
    }

    @Test
    void localesFromMinecraftCodes() {
        assertEquals(Locale.forLanguageTag("pt-BR"), StatFormat.locale("pt_br"));
        assertEquals(Locale.US, StatFormat.locale(""));
        assertEquals(Locale.US, StatFormat.locale(null));
    }
}
