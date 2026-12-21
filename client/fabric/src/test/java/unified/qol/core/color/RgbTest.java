package unified.qol.core.color;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

class RgbTest {
    @Test
    void parsesLongAndShortHexWithOrWithoutHash() {
        assertEquals(OptionalInt.of(0x8CE68C), Rgb.parseHex("#8CE68C"));
        assertEquals(OptionalInt.of(0x8CE68C), Rgb.parseHex("8ce68c"));
        assertEquals(OptionalInt.of(0xFFAA55), Rgb.parseHex(" #fa5 "));
        assertEquals(OptionalInt.of(0x000000), Rgb.parseHex("#000"));
    }

    @Test
    void rejectsEverythingElse() {
        for (String bad : new String[] {null, "", "#", "#12345", "#1234567", "#GG0000", "0x112233", "#11223344",
                "12 34 56"}) {
            assertEquals(OptionalInt.empty(), Rgb.parseHex(bad), String.valueOf(bad));
        }
    }

    @Test
    void formatsAndSplitsChannels() {
        assertEquals("#0A0B0C", Rgb.hex(0x0A0B0C));
        assertEquals(0xFF0A0B0C, Rgb.argb(0x0A0B0C));
        assertEquals(0xFF123456, Rgb.argb(0xAB123456)); // alpha bits are dropped first
        assertEquals(0x12, Rgb.red(0x123456));
        assertEquals(0x34, Rgb.green(0x123456));
        assertEquals(0x56, Rgb.blue(0x123456));
        assertEquals(0xFF00FF, Rgb.of(300, -5, 255));
        assertTrue(Rgb.valid(0xFFFFFF));
        assertFalse(Rgb.valid(0x1000000));
        assertFalse(Rgb.valid(-1));
    }

    @Test
    void presetPaletteIsDistinctAndOpaqueRgb() {
        assertEquals(16, ColorPickerScreen.PRESET_COLORS.size());
        assertEquals(16, ColorPickerScreen.PRESET_COLORS.stream().distinct().count());
        assertTrue(ColorPickerScreen.PRESET_COLORS.stream().allMatch(Rgb::valid));
    }
}
