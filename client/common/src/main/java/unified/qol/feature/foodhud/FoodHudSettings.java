package unified.qol.feature.foodhud;

import unified.qol.core.ApplyMode;
import unified.qol.core.ConflictDescriptor;
import unified.qol.core.FeatureCategory;
import unified.qol.core.FeatureDescriptor;
import unified.qol.core.SettingDescriptor.BooleanSetting;
import unified.qol.core.SettingDescriptor.EnumSetting;
import java.util.List;

/** Food HUD descriptor and setting keys (food-hud-v1.md §6). Free of Minecraft types. */
public final class FoodHudSettings {
    public static final String ID = "food_hud";
    public static final String APPLESKIN = "appleskin";

    public static final String SATURATION_OVERLAY = "saturation_overlay";
    public static final String FOOD_PREVIEW = "food_preview";
    public static final String HEALTH_PREVIEW = "health_preview";
    public static final String OFFHAND_PREVIEW = "offhand_preview";
    public static final String TOOLTIP = "tooltip";
    public static final String MATCH_ANIMATIONS = "match_animations";
    /**
     * The former on/off setting of the F3 line, removed in ED2.1: the line is now a Unified debug metric whose mode
     * lives with Enhanced Debug's metrics; the configuration migration carries an explicit {@code false} over as Off.
     */
    public static final String LEGACY_DEBUG_INFO = "debug_info";

    /** Translation key of the F3 line (food, saturation). */
    public static final String DEBUG_LINE_KEY = "qol_unified.food_hud.debug";

    public static final String TOOLTIP_OFF = "off";
    public static final String TOOLTIP_SHIFT = "shift";
    public static final String TOOLTIP_ALWAYS = "always";

    public static final FeatureDescriptor DESCRIPTOR = new FeatureDescriptor(ID, FeatureCategory.HUD_INFORMATION,
            true, ApplyMode.LIVE,
            List.of(
                    new BooleanSetting(SATURATION_OVERLAY, true, ApplyMode.LIVE),
                    new BooleanSetting(FOOD_PREVIEW, true, ApplyMode.LIVE),
                    new BooleanSetting(HEALTH_PREVIEW, true, ApplyMode.LIVE),
                    new BooleanSetting(OFFHAND_PREVIEW, true, ApplyMode.LIVE),
                    new EnumSetting(TOOLTIP, TOOLTIP_ALWAYS, List.of(TOOLTIP_OFF, TOOLTIP_SHIFT, TOOLTIP_ALWAYS),
                            ApplyMode.LIVE),
                    new BooleanSetting(MATCH_ANIMATIONS, true, ApplyMode.LIVE)),
            List.of(new ConflictDescriptor(APPLESKIN, "qol_unified.feature.food_hud.conflict.appleskin")));

    private FoodHudSettings() {
    }
}
