package unified.qol.feature.inventorytabs;

import java.util.List;
import unified.qol.core.ApplyMode;
import unified.qol.core.ConflictDescriptor;
import unified.qol.core.FeatureCategory;
import unified.qol.core.FeatureDescriptor;

/**
 * Inventory Tabs descriptor (inventory-tabs-v1.md §11): one LIVE switch, on by default (PO, 2026-11-30). Competing tab
 * mods turn it off by default (§12, CMP-2); their Fabric mod ids were read from each project's build files on
 * 2026-11-30: {@code inventorytabs} (Inventory Tabs Next, Improved Inventory Tabs) and {@code inventory_tabs}
 * (Inventory Tabs by Sisby folk).
 */
public final class InventoryTabsSettings {
    public static final String ID = "inventory_tabs";
    public static final String INVENTORY_TABS_NEXT = "inventorytabs";
    public static final String INVENTORY_TABS = "inventory_tabs";
    private static final String PREFIX = "qol_unified.feature." + ID + ".";

    public static final FeatureDescriptor DESCRIPTOR = new FeatureDescriptor(ID, FeatureCategory.INVENTORY, true,
            ApplyMode.LIVE, List.of(),
            List.of(new ConflictDescriptor(INVENTORY_TABS_NEXT, PREFIX + "conflict.inventorytabs"),
                    new ConflictDescriptor(INVENTORY_TABS, PREFIX + "conflict.inventory_tabs")));

    private InventoryTabsSettings() {
    }
}
