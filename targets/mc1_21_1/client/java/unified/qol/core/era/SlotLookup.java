package unified.qol.core.era;

import net.minecraft.world.inventory.Slot;
import unified.qol.mixin.ContainerScreenEraAccessor;
import unified.qol.mixin.ContainerScreenSlotsAccessor;

/** 1.21.1 slot hit testing: vanilla's own slot lookup at the event coordinates. */
public final class SlotLookup {
    private SlotLookup() {}

    public static Slot at(ContainerScreenSlotsAccessor screen, double x, double y) {
        return ((ContainerScreenEraAccessor) screen).qolUnified$slotAt(x, y);
    }

    /** Whether vanilla handles the wheel over this slot itself: never before bundles got their selection in 1.21.2. */
    public static boolean vanillaWheel(ContainerScreenSlotsAccessor screen, Slot slot) {
        return false;
    }

    /** Slot positions are read while drawing and hit testing: nothing to rebuild after they change. */
    public static void relayout(ContainerScreenSlotsAccessor screen) {
    }
}
