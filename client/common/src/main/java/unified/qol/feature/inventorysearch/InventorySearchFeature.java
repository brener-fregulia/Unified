package unified.qol.feature.inventorysearch;

import java.util.Objects;
import unified.qol.core.Feature;
import unified.qol.core.FeatureContext;
import unified.qol.core.FeatureDescriptor;
import unified.qol.search.item.ItemSearchResources;

/**
 * Inventory Search (inventory-search-v1.md). The screen hooks and the slot Mixin are installed once and act only while
 * this feature is active, so switching it is LIVE: an open screen hides or shows its field on the next tick, and
 * newly opened screens follow the switch. While enabled it retains the shared item search data (English names,
 * aliases; {@link ItemSearchResources}) that Unified Search may also use, so it works with Unified Search off.
 */
public final class InventorySearchFeature implements Feature {
    private static volatile boolean active;
    private static volatile FeatureContext context;

    @Override
    public FeatureDescriptor descriptor() {
        return InventorySearchSettings.DESCRIPTOR;
    }

    @Override
    public void enable(FeatureContext context) {
        Objects.requireNonNull(context, "context");
        if (!active) {
            ItemSearchResources.retain();
        }
        InventorySearchFeature.context = context;
        active = true;
    }

    @Override
    public void disable() {
        if (active) {
            active = false;
            ItemSearchResources.release();
        }
        context = null;
    }

    /**
     * "Search inside containers" (US2.2): read on use, so a change applies on the open screen's next tick. False while
     * the feature is off.
     */
    public static boolean searchInsideContainers() {
        FeatureContext c = context;
        if (!active || c == null) {
            return false;
        }
        var settings = c.settings();
        return settings != null && settings.getBoolean(InventorySearchSettings.SEARCH_INSIDE_CONTAINERS);
    }

    public static boolean isActive() {
        return active;
    }
}
