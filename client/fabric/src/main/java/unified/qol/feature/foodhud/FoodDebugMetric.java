package unified.qol.feature.foodhud;

import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import unified.qol.core.debug.DebugMetric;
import unified.qol.core.debug.DebugMetrics;

/**
 * The Food HUD's F3 line (food-hud-v1.md §6.2, enhanced-debug-v1.md §6.1): food level and saturation as the server
 * last sent them, as a Unified debug metric with its own mode and color. Exhaustion is never shown: the client does
 * not receive it (R-8). Draws nothing while the Food HUD is off.
 */
public final class FoodDebugMetric implements DebugMetric {
    public static final FoodDebugMetric INSTANCE = new FoodDebugMetric();
    /** Also the identifier of the former vanilla debug entry, {@code qol_unified:food_hud}. */
    public static final String ID = FoodHudSettings.ID;
    static final String NAME = "qol_unified.debug_metric.food_hud";

    private FoodDebugMetric() {
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String nameKey() {
        return NAME;
    }

    @Override
    public int defaultRgb() {
        return DebugMetrics.VANILLA_RGB;
    }

    @Override
    public String featureId() {
        return FoodHudSettings.ID;
    }

    @Override
    public List<String> lines() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (FoodHudFeature.activeSettings() == null || player == null) {
            return List.of();
        }
        var food = player.getFoodData();
        return List.of(line(food.getFoodLevel(), food.getSaturationLevel()));
    }

    static String line(int foodLevel, float saturation) {
        return I18n.get(FoodHudSettings.DEBUG_LINE_KEY, foodLevel, String.format(Locale.ROOT, "%.1f", saturation));
    }
}
