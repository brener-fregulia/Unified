package unified.qol.feature.enhancedstats;

import java.util.Map;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import unified.qol.QolUnifiedClient;
import unified.qol.core.CoreRuntime;
import unified.qol.mixin.StatsScreenAccessor;

/** Entry points of Enhanced Statistics (enhanced-statistics-v1.md §6). */
public final class EnhancedStatsHooks {
    private EnhancedStatsHooks() {
    }

    /**
     * Called by Mixin ES-1 for every screen being opened: a vanilla Statistics screen (exactly that class) becomes the
     * enhanced one while the feature is active, keeping its parent screen and counter. Anything else is returned as is.
     */
    public static Screen replace(Screen screen) {
        if (screen == null || screen.getClass() != StatsScreen.class || !EnhancedStatsFeature.isActive()) {
            return screen;
        }
        var vanilla = (StatsScreenAccessor) screen;
        return new EnhancedStatsScreen(vanilla.qolUnified$lastScreen(), vanilla.qolUnified$stats());
    }

    /** Saves the screen preferences through the Core (Q-ES1); only called when they changed and the feature is on. */
    static void save(StatsPrefs prefs) {
        CoreRuntime core = QolUnifiedClient.core();
        if (core == null || !EnhancedStatsFeature.isActive()) {
            return;
        }
        var choice = core.choices().get(EnhancedStatsSettings.ID);
        var settings = choice.settings()
                .with(EnhancedStatsSettings.LAST_TAB, prefs.tab().id())
                .with(EnhancedStatsSettings.HIDE_ZEROS, prefs.hideZeros())
                .with(EnhancedStatsSettings.VIEW, prefs.viewSetting());
        core.saveAndApply(Map.of(EnhancedStatsSettings.ID, choice.withSettings(settings)));
    }
}
