package unified.qol.feature.enhanceddebug;

import java.util.List;
import java.util.regex.Pattern;
import unified.qol.core.ApplyMode;
import unified.qol.core.FeatureCategory;
import unified.qol.core.FeatureDescriptor;
import unified.qol.core.SettingDescriptor.EnumSetting;
import unified.qol.core.SettingDescriptor.IntegerSetting;
import unified.qol.core.SettingDescriptor.MapSetting;
import unified.qol.core.color.Rgb;
import unified.qol.core.debug.DebugMetrics;
import unified.qol.core.debug.MetricMode;

/**
 * Enhanced Debug descriptor (enhanced-debug-v1.md §4.3). Two maps, both edited outside the descriptor rows:
 * <ul>
 *   <li>{@code colors}: one entry per debug entry the player recolored, keyed by the entry's identifier
 *       ({@code namespace:path}); an entry without one keeps its palette or vanilla color (ED1);</li>
 *   <li>{@code metrics}: one entry per Unified debug metric whose mode or color differs from its default (ED2),
 *       edited in the Enhanced Statistics settings.</li>
 * </ul>
 * The vanilla visibility of each debug entry stays in the game's own debug-profile.json and is never written here.
 */
public final class EnhancedDebugSettings {
    public static final String ID = DebugMetrics.OWNER;
    public static final String COLORS = DebugMetrics.COLORS;
    public static final String METRICS = DebugMetrics.METRICS;
    public static final String RGB = DebugMetrics.RGB;
    public static final String MODE = DebugMetrics.MODE;
    /** {@code namespace:path} as Minecraft identifiers allow them. */
    public static final Pattern ENTRY_ID = Pattern.compile("[a-z0-9_.-]{1,64}:[a-z0-9_./-]{1,128}");
    public static final int MAX_COLORS = 256;
    public static final int MAX_METRICS = 32;

    public static final FeatureDescriptor DESCRIPTOR = new FeatureDescriptor(ID, FeatureCategory.HUD_INFORMATION, true,
            ApplyMode.LIVE,
            List.of(new MapSetting(COLORS, ENTRY_ID, MAX_COLORS,
                            List.of(new IntegerSetting(RGB, 0xE0E0E0, 0, Rgb.MAX, ApplyMode.LIVE)), ApplyMode.LIVE),
                    new MapSetting(METRICS, DebugMetrics.ID, MAX_METRICS,
                            List.of(new EnumSetting(MODE, MetricMode.OFF.id(), MetricMode.IDS, ApplyMode.LIVE),
                                    new IntegerSetting(RGB, 0xE0E0E0, 0, Rgb.MAX, ApplyMode.LIVE)),
                            ApplyMode.LIVE)),
            List.of());

    private EnhancedDebugSettings() {
    }
}
