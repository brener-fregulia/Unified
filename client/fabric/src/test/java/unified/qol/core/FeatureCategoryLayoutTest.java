package unified.qol.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import unified.qol.feature.inventorysearch.InventorySearchSettings;
import unified.qol.feature.inventorytabs.InventoryTabsSettings;
import unified.qol.feature.mousetweaks.MouseTweaksSettings;
import unified.qol.feature.shulkerpreview.ShulkerPreviewSettings;
import unified.qol.feature.unifiedsearch.UnifiedSearchSettings;

/** The Search category (US2.2, PO 2026-12-10): both search features, right after Inventory; ids unchanged. */
class FeatureCategoryLayoutTest {
    @Test
    void searchFeaturesLiveInSearch() {
        assertEquals(FeatureCategory.SEARCH, InventorySearchSettings.DESCRIPTOR.category());
        assertEquals(FeatureCategory.SEARCH, UnifiedSearchSettings.DESCRIPTOR.category());
        assertEquals("inventory_search", InventorySearchSettings.DESCRIPTOR.id());
        assertEquals("unified_search", UnifiedSearchSettings.DESCRIPTOR.id());
    }

    @Test
    void inventoryKeepsItsOtherFeatures() {
        for (FeatureDescriptor d : List.of(ShulkerPreviewSettings.DESCRIPTOR, MouseTweaksSettings.DESCRIPTOR,
                InventoryTabsSettings.DESCRIPTOR)) {
            assertEquals(FeatureCategory.INVENTORY, d.category(), d.id());
        }
    }

    @Test
    void searchFollowsInventory() {
        assertEquals(FeatureCategory.INVENTORY.ordinal() + 1, FeatureCategory.SEARCH.ordinal());
    }
}
