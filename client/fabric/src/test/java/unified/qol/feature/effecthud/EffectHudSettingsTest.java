package unified.qol.feature.effecthud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import unified.qol.core.ApplyMode;
import unified.qol.core.FeatureCategory;
import unified.qol.core.SettingDescriptor.BooleanSetting;
import unified.qol.core.SettingsSnapshot;

class EffectHudSettingsTest {
    @Test
    void descriptorMatchesTheApprovedScope() {
        var d = EffectHudSettings.DESCRIPTOR;
        assertEquals("effect_hud", d.id());
        assertEquals(FeatureCategory.HUD_INFORMATION, d.category());
        assertTrue(d.defaultEnabled());
        assertEquals(ApplyMode.LIVE, d.toggleMode());
        assertEquals(List.of(new BooleanSetting("show_duration_bar", true, ApplyMode.LIVE),
                new BooleanSetting("show_effect_level", true, ApplyMode.LIVE),
                new BooleanSetting("use_roman_numerals", true, ApplyMode.LIVE)), d.settings());
        assertEquals(Map.of("use_roman_numerals", "show_effect_level"), d.requires());
        assertEquals(List.of(), d.conflicts());
    }

    @Test
    void numberFormatAppliesOnlyWhileTheLevelIsShownAndKeepsItsValue() {
        var d = EffectHudSettings.DESCRIPTOR;
        var s = SettingsSnapshot.defaults(d).with(EffectHudSettings.USE_ROMAN_NUMERALS, false);
        assertTrue(d.settingApplies(EffectHudSettings.USE_ROMAN_NUMERALS, s));
        var hidden = s.with(EffectHudSettings.SHOW_EFFECT_LEVEL, false);
        assertFalse(d.settingApplies(EffectHudSettings.USE_ROMAN_NUMERALS, hidden));
        assertTrue(d.settingApplies(EffectHudSettings.SHOW_DURATION_BAR, hidden), "independent settings apply");
        var shownAgain = hidden.with(EffectHudSettings.SHOW_EFFECT_LEVEL, true);
        assertFalse(shownAgain.getBoolean(EffectHudSettings.USE_ROMAN_NUMERALS), "the chosen format is kept");
    }

    @Test
    void switchIsLiveAndSettingsAreReadOnUse() {
        var feature = new EffectHudFeature(() -> { });
        assertNull(EffectHudFeature.activeSettings());
        SettingsSnapshot[] current = {SettingsSnapshot.defaults(EffectHudSettings.DESCRIPTOR)};
        feature.enable(() -> current[0]);
        assertSame(current[0], EffectHudFeature.activeSettings());
        current[0] = current[0].with(EffectHudSettings.USE_ROMAN_NUMERALS, false);
        assertFalse(EffectHudFeature.activeSettings().getBoolean(EffectHudSettings.USE_ROMAN_NUMERALS));
        EffectHudState.TRACKER.observe("speed", 100, 0);
        feature.disable();
        assertNull(EffectHudFeature.activeSettings());
        assertEquals(0, EffectHudState.TRACKER.size(), "disabling forgets tracked durations");
    }

    @Test
    void barAndLevelGeometry() {
        assertEquals(0, EffectHudRenderer.litWidth(0f));
        assertEquals(0, EffectHudRenderer.litWidth(Float.NaN));
        assertEquals(1, EffectHudRenderer.litWidth(0.001f), "any time left shows");
        assertEquals(9, EffectHudRenderer.litWidth(0.5f));
        assertEquals(18, EffectHudRenderer.litWidth(1f));
        assertEquals(18, EffectHudRenderer.litWidth(2f));
        assertEquals(1f, EffectHudRenderer.scale(20));
        assertEquals(0.5f, EffectHudRenderer.scale(40));
        assertTrue(EffectHudRenderer.scale(60) * 60 <= EffectHudRenderer.LEVEL_MAX_WIDTH + 1e-4);
    }
}
