package unified.qol.feature.armorhud;

import java.util.List;
import java.util.Map;
import unified.qol.core.ApplyMode;
import unified.qol.core.FeatureCategory;
import unified.qol.core.FeatureDescriptor;
import unified.qol.core.SettingDescriptor.BooleanSetting;
import unified.qol.core.SettingDescriptor.EnumSetting;
import unified.qol.core.SettingsRule;

/**
 * Armor HUD descriptor and setting keys (armor-hud-v1.md §3; FR1, approved by the PO 2026-12-10; slot backgrounds and
 * number position and size, FR1.1, approved 2026-12-11).
 */
public final class ArmorHudSettings {
    public static final String ID = "armor_hud";
    /** The hotbar-style frame behind the four slots (FR1.1; off by default). */
    public static final String SHOW_SLOT_BACKGROUNDS = "show_slot_backgrounds";
    public static final String SHOW_NUMERIC_DURABILITY = "show_numeric_durability";
    /** Above or below the pieces; only while numbers are shown (FR1.1). */
    public static final String NUMERIC_DURABILITY_POSITION = "numeric_durability_position";
    public static final String POSITION_ABOVE = "above";
    public static final String POSITION_BELOW = "below";
    /** 50, 75 or 100 percent of the font size; only while numbers are shown (FR1.1). */
    public static final String NUMERIC_DURABILITY_SCALE = "numeric_durability_scale";
    public static final List<String> SCALES = List.of("50", "75", "100");

    public static final FeatureDescriptor DESCRIPTOR = new FeatureDescriptor(ID, FeatureCategory.HUD_INFORMATION, true,
            ApplyMode.LIVE,
            List.of(
                    new BooleanSetting(SHOW_SLOT_BACKGROUNDS, false, ApplyMode.LIVE),
                    new BooleanSetting(SHOW_NUMERIC_DURABILITY, false, ApplyMode.LIVE),
                    new EnumSetting(NUMERIC_DURABILITY_POSITION, POSITION_ABOVE,
                            List.of(POSITION_ABOVE, POSITION_BELOW), ApplyMode.LIVE),
                    new EnumSetting(NUMERIC_DURABILITY_SCALE, "75", SCALES, ApplyMode.LIVE)),
            List.of(), SettingsRule.NONE,
            Map.of(NUMERIC_DURABILITY_POSITION, SHOW_NUMERIC_DURABILITY,
                    NUMERIC_DURABILITY_SCALE, SHOW_NUMERIC_DURABILITY));

    private ArmorHudSettings() {
    }
}
