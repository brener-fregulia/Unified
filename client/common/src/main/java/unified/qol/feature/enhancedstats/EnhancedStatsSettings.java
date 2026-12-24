package unified.qol.feature.enhancedstats;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import unified.qol.core.ApplyMode;
import unified.qol.core.FeatureCategory;
import unified.qol.core.FeatureDescriptor;
import unified.qol.core.SettingDescriptor.BooleanSetting;
import unified.qol.core.SettingDescriptor.EnumSetting;
import unified.qol.core.SettingDescriptor.MapSetting;

/**
 * Enhanced Statistics descriptor (enhanced-statistics-v1.md §7). The switch, plus the screen preferences remembered
 * between sessions (Q-ES1): the last tab, hide zeros, and the `view` map (one entry per tab: sort key, direction and,
 * for General, the unit group). The screen writes them when it closes; the workspace shows them like any setting.
 */
public final class EnhancedStatsSettings {
    public static final String ID = "enhanced_statistics";
    public static final String LAST_TAB = "last_tab";
    public static final String HIDE_ZEROS = "hide_zeros";
    public static final String VIEW = "view";

    static final MapSetting VIEW_SETTING = new MapSetting(VIEW, Pattern.compile("general|items|mobs"), 3,
            List.of(new EnumSetting(StatsPrefs.SORT, SortKey.NAME.id(),
                            Arrays.stream(SortKey.values()).map(SortKey::id).toList(), ApplyMode.LIVE),
                    new BooleanSetting(StatsPrefs.DESCENDING, false, ApplyMode.LIVE),
                    new EnumSetting(StatsPrefs.GROUP, UnitGroup.ALL.id(),
                            Arrays.stream(UnitGroup.values()).map(UnitGroup::id).toList(), ApplyMode.LIVE)),
            ApplyMode.LIVE);

    public static final FeatureDescriptor DESCRIPTOR = new FeatureDescriptor(ID, FeatureCategory.HUD_INFORMATION, true,
            ApplyMode.LIVE,
            List.of(new EnumSetting(LAST_TAB, StatsTab.GENERAL.id(),
                            Arrays.stream(StatsTab.values()).map(StatsTab::id).toList(), ApplyMode.LIVE),
                    new BooleanSetting(HIDE_ZEROS, false, ApplyMode.LIVE),
                    VIEW_SETTING),
            List.of());

    private EnhancedStatsSettings() {
    }
}
