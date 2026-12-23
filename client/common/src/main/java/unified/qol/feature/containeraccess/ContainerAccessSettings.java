package unified.qol.feature.containeraccess;

import java.util.List;
import unified.qol.core.ApplyMode;
import unified.qol.core.ConflictDescriptor;
import unified.qol.core.FeatureCategory;
import unified.qol.core.FeatureDescriptor;
import unified.qol.core.SettingDescriptor.BooleanSetting;

/** Container Access descriptor (container-access-v1.md §4). Free of Minecraft types. */
public final class ContainerAccessSettings {
    public static final String ID = "container_access";
    public static final String SIGNS = "wall_signs";
    public static final String FRAMES = "item_frames";
    public static final String HANGING_SIGNS = "hanging_signs";

    /** ClickThrough and the mods derived from it; all use this id. */
    static final String CLICK_THROUGH = "clickthrough";

    public static final FeatureDescriptor DESCRIPTOR = new FeatureDescriptor(ID, FeatureCategory.INVENTORY, true,
            ApplyMode.LIVE,
            List.of(
                    new BooleanSetting(SIGNS, true, ApplyMode.LIVE),
                    new BooleanSetting(FRAMES, true, ApplyMode.LIVE),
                    new BooleanSetting(HANGING_SIGNS, true, ApplyMode.LIVE)),
            List.of(new ConflictDescriptor(CLICK_THROUGH, "qol_unified.feature.container_access.conflict.clickthrough")));

    private ContainerAccessSettings() {
    }
}
