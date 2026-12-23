package unified.qol.feature.lightoverlay;

import java.util.List;
import unified.qol.core.ApplyMode;
import unified.qol.core.FeatureCategory;
import unified.qol.core.FeatureDescriptor;
import unified.qol.core.SettingDescriptor.BooleanSetting;
import unified.qol.core.SettingDescriptor.IntegerSetting;

/** Numeric Light Overlay descriptor (light-overlay-v1.md §3). Free of Minecraft types. */
public final class LightOverlaySettings {
    public static final String ID = "light_overlay";
    public static final String BLOCK = "show_block_light";
    public static final String SKY = "show_sky_light";
    public static final String HORIZONTAL = "horizontal_range";
    public static final String VERTICAL = "vertical_range";
    public static final String HINT = "spawn_surface_hint";

    public static final int MAX_HORIZONTAL = 32;
    public static final int MAX_VERTICAL = 16;

    /** LIVE and on by default; the numbers themselves stay hidden until the player presses the shortcut. */
    public static final FeatureDescriptor DESCRIPTOR = new FeatureDescriptor(ID, FeatureCategory.HUD_INFORMATION, true,
            ApplyMode.LIVE,
            List.of(
                    new BooleanSetting(BLOCK, true, ApplyMode.LIVE),
                    new BooleanSetting(SKY, false, ApplyMode.LIVE),
                    new IntegerSetting(HORIZONTAL, 12, 4, MAX_HORIZONTAL, ApplyMode.LIVE),
                    new IntegerSetting(VERTICAL, 6, 2, MAX_VERTICAL, ApplyMode.LIVE),
                    new BooleanSetting(HINT, false, ApplyMode.LIVE)),
            List.of());

    private LightOverlaySettings() {
    }
}
