package unified.qol.feature.effecthud;

import java.util.List;
import java.util.Map;
import unified.qol.core.ApplyMode;
import unified.qol.core.FeatureCategory;
import unified.qol.core.FeatureDescriptor;
import unified.qol.core.SettingDescriptor.BooleanSetting;
import unified.qol.core.SettingsRule;

/**
 * Effect HUD descriptor and setting keys (effect-hud-v1.md §6; EH1, approved by the PO 2026-12-10). Free of Minecraft
 * types. "Use Roman numerals" applies only while "Show effect level" is on ({@link FeatureDescriptor#requires}).
 */
public final class EffectHudSettings {
    public static final String ID = "effect_hud";

    public static final String SHOW_DURATION_BAR = "show_duration_bar";
    public static final String SHOW_EFFECT_LEVEL = "show_effect_level";
    /** The brief's recommended {@code useRomanNumerals}, in the setting-key convention (snake_case). */
    public static final String USE_ROMAN_NUMERALS = "use_roman_numerals";

    public static final String EXPIRATION_WARNING = "expiration_warning";

    public static final FeatureDescriptor DESCRIPTOR = new FeatureDescriptor(ID, FeatureCategory.HUD_INFORMATION, true,
            ApplyMode.LIVE,
            List.of(
                    new BooleanSetting(SHOW_DURATION_BAR, true, ApplyMode.LIVE),
                    new BooleanSetting(SHOW_EFFECT_LEVEL, true, ApplyMode.LIVE),
                    new BooleanSetting(USE_ROMAN_NUMERALS, true, ApplyMode.LIVE),
                    new BooleanSetting(EXPIRATION_WARNING, true, ApplyMode.LIVE)),
            List.of(), SettingsRule.NONE, Map.of(USE_ROMAN_NUMERALS, SHOW_EFFECT_LEVEL));

    private EffectHudSettings() {
    }
}
