package unified.qol.feature.inventorysearch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import unified.qol.core.ApplyMode;
import unified.qol.core.FeatureCategory;
import unified.qol.core.SettingDescriptor.BooleanSetting;
import unified.qol.core.SettingsSnapshot;

class InventorySearchSettingsTest {
    @AfterEach
    void deactivate() {
        new InventorySearchFeature().disable();
    }

    @Test
    void descriptorMatchesTheApprovedScope() {
        var d = InventorySearchSettings.DESCRIPTOR;
        assertEquals("inventory_search", d.id());
        assertEquals(FeatureCategory.SEARCH, d.category());
        assertTrue(d.defaultEnabled());
        assertEquals(ApplyMode.LIVE, d.toggleMode());
        assertEquals(List.of(new BooleanSetting("search_inside_containers", true, ApplyMode.LIVE)), d.settings(),
                "US2.2: one LIVE setting, on by default");
        assertEquals(List.of(), d.conflicts());
        assertEquals(List.of("jei", "roughlyenoughitems", "emi"), InventorySearchSettings.RECIPE_VIEWERS);
    }

    @Test
    void switchIsLive() {
        assertFalse(InventorySearchFeature.isActive());
        var feature = new InventorySearchFeature();
        feature.enable(() -> null);
        assertTrue(InventorySearchFeature.isActive());
        feature.disable();
        assertFalse(InventorySearchFeature.isActive());
    }

    @Test
    void searchInsideContainersIsReadOnUse() {
        var feature = new InventorySearchFeature();
        assertFalse(InventorySearchFeature.searchInsideContainers(), "off while the feature is off");
        SettingsSnapshot[] current = {SettingsSnapshot.defaults(InventorySearchSettings.DESCRIPTOR)};
        feature.enable(() -> current[0]);
        assertTrue(InventorySearchFeature.searchInsideContainers(), "default ON");
        current[0] = current[0].with(InventorySearchSettings.SEARCH_INSIDE_CONTAINERS, false);
        assertFalse(InventorySearchFeature.searchInsideContainers(), "a LIVE change applies without re-enabling");
        feature.disable();
        assertFalse(InventorySearchFeature.searchInsideContainers());
    }
}
