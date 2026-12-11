package unified.qol.feature.armorhud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** armor-hud-v1.md §3: beside the offhand slot, on its side, never over the hotbar, offhand or screen edge. */
class ArmorHudLayoutTest {
    @Test
    void rightHandedPlayerLeftOfTheOffhandSlot() {
        var o = ArmorHudLayout.place(427, 240, true); // 854 × 480 at GUI scale 2
        assertNotNull(o);
        int center = 427 / 2;
        assertEquals(center - 120 - 7 - 82, o.x());
        assertEquals(240 - 22, o.y());
        assertTrue(o.x() + ArmorHudLayout.WIDTH <= center - 120, "left of the offhand slot");
        assertEquals(o.x() + 3, o.itemX(0), "helmet first");
        assertEquals(o.x() + 3 + 60, o.itemX(3), "boots last");
        assertEquals(240 - 19, o.itemY(), "items on the hotbar's item row");
    }

    @Test
    void leftHandedPlayerMirrored() {
        var o = ArmorHudLayout.place(960, 540, false);
        int center = 480;
        assertEquals(center + 120 + 7, o.x(), "right of the offhand slot");
        assertTrue(o.x() + ArmorHudLayout.WIDTH <= 960 - 2);
        assertTrue(o.itemX(0) < o.itemX(1), "still helmet to boots, left to right");
    }

    @Test
    void neverOverTheHotbarOrTheAttackIndicator() {
        for (int w = 422; w <= 4000; w += 7) {
            for (boolean left : new boolean[] {true, false}) {
                var o = ArmorHudLayout.place(w, 300, left);
                int center = w / 2;
                assertNotNull(o, "fits at " + w);
                boolean clear = o.x() + ArmorHudLayout.WIDTH <= center - 120 || o.x() >= center + 120;
                assertTrue(clear, "outside hotbar, offhand slot and attack indicator at " + w);
            }
        }
    }

    @Test
    void tooNarrowMeansNotDrawn() {
        assertNull(ArmorHudLayout.place(284, 160, true), "854 × 480 at GUI scale 3");
        assertNull(ArmorHudLayout.place(284, 160, false));
        assertNull(ArmorHudLayout.place(421, 240, true));
        assertNotNull(ArmorHudLayout.place(422, 240, true));
        assertNull(ArmorHudLayout.place(1000, 10, true));
    }

    @Test
    void numbersFitOneSlot() {
        assertEquals(1f, ArmorHudLayout.numberScale(11), "two digits at full size");
        assertEquals(1f, ArmorHudLayout.numberScale(15));
        assertTrue(ArmorHudLayout.numberScale(17) * 17 <= 15.0001f, "407 shrinks a little");
        assertTrue(ArmorHudLayout.numberScale(23) * 23 <= 15.0001f, "2031 shrinks");
        assertTrue(ArmorHudLayout.numberScale(59) * 59 <= 15.0001f, "ten digits shrink too");
    }

    @Test
    void descriptor() {
        var d = ArmorHudSettings.DESCRIPTOR;
        assertEquals("armor_hud", d.id());
        assertEquals(unified.qol.core.FeatureCategory.HUD_INFORMATION, d.category());
        assertTrue(d.defaultEnabled());
        var live = unified.qol.core.ApplyMode.LIVE;
        assertEquals(java.util.List.of(
                new unified.qol.core.SettingDescriptor.BooleanSetting("show_slot_backgrounds", false, live),
                new unified.qol.core.SettingDescriptor.BooleanSetting("show_numeric_durability", false, live),
                new unified.qol.core.SettingDescriptor.EnumSetting("numeric_durability_position", "above",
                        java.util.List.of("above", "below"), live),
                new unified.qol.core.SettingDescriptor.EnumSetting("numeric_durability_scale", "75",
                        java.util.List.of("50", "75", "100"), live)), d.settings());
        assertEquals(java.util.Map.of("numeric_durability_position", "show_numeric_durability",
                "numeric_durability_scale", "show_numeric_durability"), d.requires(),
                "position and size are inactive while numbers are off");
    }

    // ---- FR1.1: backgrounds, number position and size ----

    private static final float[] SCALES = {0.5f, 0.75f, 1f};

    @Test
    void numbersAboveNeverMoveTheStrip() {
        for (boolean backgrounds : new boolean[] {true, false}) {
            for (float scale : SCALES) {
                var style = new ArmorHudLayout.Style(backgrounds, true, false, scale);
                assertEquals(0, ArmorHudLayout.lift(style));
                var o = ArmorHudLayout.place(480, 270, true, style);
                assertEquals(270 - 22, o.y(), "at the hotbar's height");
                float top = ArmorHudLayout.numberTop(o, style, scale);
                int box = backgrounds ? o.y() : o.itemY();
                assertEquals(box, top + 9 * scale, 1e-4, "the number ends on the drawn box's top edge");
            }
        }
    }

    @Test
    void numbersBelowAreLiftedJustEnoughToStayOnScreen() {
        int[][] guis = {{480, 270}, {960, 540}, {1920, 1080}, {427, 240}, {860, 360}, {1147, 480}};
        for (int[] gui : guis) {
            for (boolean backgrounds : new boolean[] {true, false}) {
                for (float scale : SCALES) {
                    for (boolean left : new boolean[] {true, false}) {
                        var style = new ArmorHudLayout.Style(backgrounds, true, true, scale);
                        var o = ArmorHudLayout.place(gui[0], gui[1], left, style);
                        String where = gui[0] + "x" + gui[1] + " bg=" + backgrounds + " scale=" + scale;
                        assertNotNull(o, where);
                        float top = ArmorHudLayout.numberTop(o, style, scale);
                        int boxBottom = backgrounds ? o.y() + 22 : o.itemY() + 16;
                        assertEquals(boxBottom + 1, top, 1e-4, "just under the drawn box: " + where);
                        float bottom = top + 9 * scale;
                        assertTrue(bottom <= gui[1], "not clipped at the bottom: " + where);
                        assertTrue(gui[1] - bottom < 1, "no more lift than needed: " + where);
                        boolean clear = o.x() + ArmorHudLayout.WIDTH <= gui[0] / 2 - 120 || o.x() >= gui[0] / 2 + 120;
                        assertTrue(clear, "still beside the offhand slot: " + where);
                        // Chat's last line ends at height - 40: the raised strip stays below it.
                        assertTrue(o.y() >= gui[1] - 40, "below the chat: " + where);
                    }
                }
            }
        }
        assertEquals(10, ArmorHudLayout.lift(new ArmorHudLayout.Style(true, true, true, 1f)));
        assertEquals(7, ArmorHudLayout.lift(new ArmorHudLayout.Style(false, true, true, 1f)));
        assertEquals(5, ArmorHudLayout.lift(new ArmorHudLayout.Style(false, true, true, 0.75f)));
        assertEquals(3, ArmorHudLayout.lift(new ArmorHudLayout.Style(false, true, true, 0.5f)));
        assertEquals(0, ArmorHudLayout.lift(new ArmorHudLayout.Style(true, false, true, 1f)), "no numbers: no lift");
    }

    @Test
    void mirroredAndNarrowFallbackKeptForEveryStyle() {
        for (boolean below : new boolean[] {true, false}) {
            var style = new ArmorHudLayout.Style(false, true, below, 0.75f);
            assertNull(ArmorHudLayout.place(420, 240, true, style));
            assertNull(ArmorHudLayout.place(420, 240, false, style));
            var left = ArmorHudLayout.place(960, 540, true, style);
            var right = ArmorHudLayout.place(960, 540, false, style);
            assertEquals(left.y(), right.y());
            assertEquals(480 - 120 - 7 - 82, left.x());
            assertEquals(480 + 120 + 7, right.x());
        }
    }

    @Test
    void chosenScaleStillShrinksToFit() {
        assertEquals(0.75f, ArmorHudLayout.numberScale(11, 0.75f), "two digits at 75 %");
        assertEquals(0.5f, ArmorHudLayout.numberScale(23, 0.5f), "four digits fit at 50 %");
        assertTrue(ArmorHudLayout.numberScale(23, 0.75f) * 23 <= 15.0001f, "four digits shrink below 75 %");
        assertEquals(1f, ArmorHudLayout.numberScale(15, 1f));
    }
}
