package unified.qol.core.era;

import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BundleItem;
import unified.qol.mixin.ContainerScreenEraAccessor;
import unified.qol.mixin.ContainerScreenSlotsAccessor;

/** 1.21.1 slot hit testing: vanilla's own slot lookup at the event coordinates. */
public final class SlotLookup {
    private SlotLookup() {}

    public static Slot at(ContainerScreenSlotsAccessor screen, double x, double y) {
        return ((ContainerScreenEraAccessor) screen).qolUnified$slotAt(x, y);
    }

    /**
     * Whether the wheel over this slot is left to vanilla: bundles, as in later releases. Vanilla has no wheel for them
     * before 1.21.2, but a transfer places one item with a right click, and that takes an item out of a carried bundle.
     */
    public static boolean vanillaWheel(ContainerScreenSlotsAccessor screen, Slot slot) {
        return slot.getItem().getItem() instanceof BundleItem;
    }

    /** Slot positions are read while drawing and hit testing: nothing to rebuild after they change. */
    public static void relayout(ContainerScreenSlotsAccessor screen) {
    }
}
