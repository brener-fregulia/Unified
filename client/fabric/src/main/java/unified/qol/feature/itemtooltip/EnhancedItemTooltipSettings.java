package unified.qol.feature.itemtooltip;

import java.util.List;
import unified.qol.core.ApplyMode;
import unified.qol.core.FeatureCategory;
import unified.qol.core.FeatureDescriptor;
import unified.qol.core.SettingDescriptor.BooleanSetting;

/** Enhanced Item Tooltip descriptor and setting keys (enhanced-item-tooltip-v1.md §5; FR1, PO 2026-12-10). */
public final class EnhancedItemTooltipSettings {
    public static final String ID = "enhanced_item_tooltip";
    public static final String SHOW_DURABILITY = "show_durability";

    public static final FeatureDescriptor DESCRIPTOR = new FeatureDescriptor(ID, FeatureCategory.INVENTORY, true,
            ApplyMode.LIVE, List.of(new BooleanSetting(SHOW_DURABILITY, true, ApplyMode.LIVE)), List.of());

    private EnhancedItemTooltipSettings() {
    }
}
