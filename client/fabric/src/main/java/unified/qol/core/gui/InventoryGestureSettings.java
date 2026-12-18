package unified.qol.core.gui;

import java.util.function.Supplier;

/**
 * Inventory Mouse Tweaks' gesture settings, published through the Core (SA3.3) so Shulker Access can give the same
 * gestures to a Shulker Box shown by Inventory Tabs without reaching into Mouse Tweaks. Null while Mouse Tweaks is
 * off.
 */
public record InventoryGestureSettings(boolean rmbDrag, boolean lmbCollect, boolean shiftDrag, boolean wheelTransfer,
        boolean wheelInverted, boolean lastToFirst) {
    private static Supplier<InventoryGestureSettings> source = () -> null;

    /** Mouse Tweaks: its current settings, or null while it is off. */
    public static void source(Supplier<InventoryGestureSettings> settings) {
        source = settings;
    }

    public static InventoryGestureSettings current() {
        return source.get();
    }

    /**
     * A vertical wheel delta as a signed push amount (SA3.4, the same rule as Mouse Tweaks): positive pushes out of
     * the hovered stack, negative pulls into it; the normal direction pushes when scrolling down.
     */
    public double pushAmount(double vertical) {
        return wheelInverted ? vertical : -vertical;
    }
}
