package unified.qol.feature.inventorytabs;

import java.util.Objects;
import unified.qol.core.Feature;
import unified.qol.core.FeatureContext;
import unified.qol.core.FeatureDescriptor;
import unified.qol.core.FeatureMaturity;

/**
 * Inventory Tabs (inventory-tabs-v1.md SA3.1): the open container first, then one tab per Shulker Box stored in it.
 * The screen hooks are installed once and act only while this feature is active, so the switch is LIVE: an open
 * screen shows or hides its tabs on the next tick, and a shown box returns to its parent.
 */
public final class InventoryTabsFeature implements Feature {
    private static volatile boolean active;

    @Override
    public FeatureDescriptor descriptor() {
        return InventoryTabsSettings.DESCRIPTOR;
    }

    /** Experimental (PO, 2026-12-01): recently implemented, with its manual QA still pending. */
    @Override
    public FeatureMaturity maturity() {
        return FeatureMaturity.EXPERIMENTAL;
    }

    @Override
    public void enable(FeatureContext context) {
        Objects.requireNonNull(context, "context");
        active = true;
    }

    @Override
    public void disable() {
        active = false;
    }

    public static boolean isActive() {
        return active;
    }
}
