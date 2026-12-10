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
        assertEquals(1, d.settings().size());
        assertEquals(new unified.qol.core.SettingDescriptor.BooleanSetting("show_numeric_durability", false,
                unified.qol.core.ApplyMode.LIVE), d.settings().getFirst());
    }
}
