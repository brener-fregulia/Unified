package unified.qol.feature.shulkeraccess;

import java.util.List;
import unified.qol.core.ApplyMode;
import unified.qol.core.FeatureCategory;
import unified.qol.core.FeatureDescriptor;
import unified.qol.core.SettingDescriptor.BooleanSetting;

/**
 * Shulker Access descriptor and setting keys (shulker-access-v1.md §10, SA2). Free of Minecraft types. Minimal by
 * design: the feature, quick access (Alt gestures) and the full panel (middle-click); placement is automatic.
 */
public final class ShulkerAccessSettings {
    public static final String ID = "shulker_access";

    public static final String QUICK_ACCESS = "quick_access";
    public static final String PANEL = "panel";

    /** On by default for the singleplayer owner (Q-SA4); it acts only where the server grants the capability. */
    public static final FeatureDescriptor DESCRIPTOR = new FeatureDescriptor(ID, FeatureCategory.INVENTORY, true,
            ApplyMode.LIVE,
            List.of(new BooleanSetting(QUICK_ACCESS, true, ApplyMode.LIVE),
                    new BooleanSetting(PANEL, false, ApplyMode.LIVE)),
            List.of());

    private ShulkerAccessSettings() {
    }
}
