package unified.qol.feature.inventorytabs;

import java.util.List;
import unified.qol.core.ApplyMode;
import unified.qol.core.FeatureCategory;
import unified.qol.core.FeatureDescriptor;

/**
 * Inventory Tabs descriptor (inventory-tabs-v1.md SA3.1): one LIVE switch, on by default, behind the experimental
 * gate. Since SA3.1 the tabs show the Shulker Boxes stored in the open container; the nearby-container navigation, its
 * competitor rules (§12) and its settings were removed. The identity and the stored switch are kept unchanged.
 */
public final class InventoryTabsSettings {
    public static final String ID = "inventory_tabs";

    public static final FeatureDescriptor DESCRIPTOR = new FeatureDescriptor(ID, FeatureCategory.INVENTORY, true,
            ApplyMode.LIVE, List.of(), List.of());

    private InventoryTabsSettings() {
    }
}
