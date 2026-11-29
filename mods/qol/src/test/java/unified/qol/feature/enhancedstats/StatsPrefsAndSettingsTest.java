package unified.qol.feature.enhancedstats;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import unified.qol.core.ApplyMode;
import unified.qol.core.FeatureCategory;
import unified.qol.core.SettingsSnapshot;

/** The descriptor, the switch and the remembered preferences (Q-ES1). */
class StatsPrefsAndSettingsTest {
    @AfterEach
    void deactivate() {
        new EnhancedStatsFeature().disable();
    }

    @Test
    void descriptorMatchesTheApprovedScope() {
        var d = EnhancedStatsSettings.DESCRIPTOR;
        assertEquals("enhanced_statistics", d.id());
        assertEquals(FeatureCategory.HUD_INFORMATION, d.category());
        assertTrue(d.defaultEnabled());
        assertEquals(ApplyMode.LIVE, d.toggleMode());
        assertEquals(List.of("last_tab", "hide_zeros", "view"), d.settings().stream().map(s -> s.key()).toList());
        d.settings().forEach(s -> assertEquals(ApplyMode.LIVE, s.applyMode(), s.key()));
        assertEquals(false, d.settings().get(1).defaultValue(), "nothing hidden unless the player asks (§7)");
    }

    @Test
    void prefsRoundTripThroughTheSettings() {
        StatsPrefs prefs = StatsPrefs.DEFAULTS.withTab(StatsTab.ITEMS).withHideZeros(true)
                .withView(StatsTab.ITEMS, new TabView(SortKey.CRAFTED, true, UnitGroup.ALL))
                .withView(StatsTab.GENERAL, new TabView(SortKey.VALUE, true, UnitGroup.DISTANCE));
        var view = prefs.viewSetting();
        assertTrue(EnhancedStatsSettings.VIEW_SETTING.accepts(view), "valid for the map setting");
        StatsPrefs read = StatsPrefs.read("items", true, view);
        assertEquals(prefs, read);
        assertEquals(SortKey.CRAFTED, read.view(StatsTab.ITEMS).sort());
        assertEquals(UnitGroup.DISTANCE, read.view(StatsTab.GENERAL).group());
    }

    @Test
    void readingIsLenient() {
        Map<String, Map<String, Object>> odd = Map.of(
                "items", Map.of("sort", "killed", "descending", true, "group", "time"), // not an Items sort
                "mobs", Map.of("sort", "killed_by", "descending", false, "group", "distance"));
        StatsPrefs read = StatsPrefs.read("nonsense", false, odd);
        assertEquals(StatsTab.GENERAL, read.tab());
        assertEquals(SortKey.NAME, read.view(StatsTab.ITEMS).sort(), "an invalid sort falls back to the name");
        assertEquals(UnitGroup.ALL, read.view(StatsTab.ITEMS).group(), "groups only apply to General");
        assertEquals(SortKey.KILLED_BY, read.view(StatsTab.MOBS).sort());
        assertEquals(StatsPrefs.DEFAULT_VIEW, read.view(StatsTab.GENERAL), "missing entry: default");
        assertEquals(StatsPrefs.DEFAULTS, StatsPrefs.read(null, false, null));
    }

    @Test
    void switchIsLiveAndPrefsComeFromTheSnapshot() {
        assertFalse(EnhancedStatsFeature.isActive());
        assertEquals(StatsPrefs.DEFAULTS, EnhancedStatsFeature.prefs(), "inactive: defaults");
        var snapshot = SettingsSnapshot.of(EnhancedStatsSettings.DESCRIPTOR, Map.of("last_tab", "mobs",
                "hide_zeros", true));
        var feature = new EnhancedStatsFeature();
        feature.enable(() -> snapshot);
        assertTrue(EnhancedStatsFeature.isActive());
        assertEquals(StatsTab.MOBS, EnhancedStatsFeature.prefs().tab());
        assertTrue(EnhancedStatsFeature.prefs().hideZeros());
        feature.disable();
        assertFalse(EnhancedStatsFeature.isActive());
    }
}
