package unified.qol.feature.itemtooltip;

import java.util.List;
import java.util.Map;
import unified.qol.core.ApplyMode;
import unified.qol.core.FeatureCategory;
import unified.qol.core.FeatureDescriptor;
import unified.qol.core.SettingDescriptor.BooleanSetting;
import unified.qol.core.SettingsRule;

/**
 * Enhanced Item Tooltip descriptor and setting keys (enhanced-item-tooltip-v1.md §5; FR1, PO 2026-12-10; enchantment
 * damage bonus, FR1.1, 2026-12-11).
 */
public final class EnhancedItemTooltipSettings {
    public static final String ID = "enhanced_item_tooltip";
    public static final String SHOW_DURABILITY = "show_durability";
    public static final String SHOW_MAX_ENCHANTMENT_LEVELS = "show_max_enchantment_levels";
    /** Applies only to the enhanced enchantment levels, and only while they are shown (EH1's dependency). */
    public static final String USE_ROMAN_NUMERALS = "use_roman_numerals";
    /** The attack damage line adds the enchantments' unconditional bonus (FR1.1, PO 2026-12-11). */
    public static final String SHOW_ENCHANTMENT_DAMAGE_BONUS = "show_enchantment_damage_bonus";

    public static final FeatureDescriptor DESCRIPTOR = new FeatureDescriptor(ID, FeatureCategory.INVENTORY, true,
            ApplyMode.LIVE,
            List.of(
                    new BooleanSetting(SHOW_DURABILITY, true, ApplyMode.LIVE),
                    new BooleanSetting(SHOW_MAX_ENCHANTMENT_LEVELS, true, ApplyMode.LIVE),
                    new BooleanSetting(USE_ROMAN_NUMERALS, true, ApplyMode.LIVE),
                    new BooleanSetting(SHOW_ENCHANTMENT_DAMAGE_BONUS, true, ApplyMode.LIVE)),
            List.of(), SettingsRule.NONE, Map.of(USE_ROMAN_NUMERALS, SHOW_MAX_ENCHANTMENT_LEVELS));

    private EnhancedItemTooltipSettings() {
    }
}
