package unified.qol.feature.armorhud;

import java.util.List;
import unified.qol.core.ApplyMode;
import unified.qol.core.FeatureCategory;
import unified.qol.core.FeatureDescriptor;
import unified.qol.core.SettingDescriptor.BooleanSetting;

/** Armor HUD descriptor and setting keys (armor-hud-v1.md §5; FR1, approved by the PO 2026-12-10). */
public final class ArmorHudSettings {
    public static final String ID = "armor_hud";
    public static final String SHOW_NUMERIC_DURABILITY = "show_numeric_durability";

    public static final FeatureDescriptor DESCRIPTOR = new FeatureDescriptor(ID, FeatureCategory.HUD_INFORMATION, true,
            ApplyMode.LIVE, List.of(new BooleanSetting(SHOW_NUMERIC_DURABILITY, false, ApplyMode.LIVE)), List.of());

    private ArmorHudSettings() {
    }
}
