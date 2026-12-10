package unified.qol.feature.inventorysearch;

import unified.qol.core.ApplyMode;
import unified.qol.core.FeatureCategory;
import unified.qol.core.FeatureDescriptor;
import unified.qol.core.SettingDescriptor.BooleanSetting;
import java.util.List;

/**
 * Inventory Search descriptor (inventory-search-v1.md §7): a LIVE switch and, since US2.2, one LIVE setting, "Search
 * inside containers" (on by default). Category Search since US2.2.
 */
public final class InventorySearchSettings {
    public static final String ID = "inventory_search";

    /**
     * Fabric mod ids of recipe viewers that bind Ctrl+F to their own search (JEI, REI, EMI). While one is installed,
     * Ctrl+F is left to it; the field is still reachable with the mouse.
     */
    public static final List<String> RECIPE_VIEWERS = List.of("jei", "roughlyenoughitems", "emi");

    /** Search the items inside shulker boxes and bundles in the slots (US2.2). */
    public static final String SEARCH_INSIDE_CONTAINERS = "search_inside_containers";

    public static final FeatureDescriptor DESCRIPTOR = new FeatureDescriptor(ID, FeatureCategory.SEARCH, true,
            ApplyMode.LIVE, List.of(new BooleanSetting(SEARCH_INSIDE_CONTAINERS, true, ApplyMode.LIVE)), List.of());

    private InventorySearchSettings() {
    }
}
