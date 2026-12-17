package unified.qol.core.era;

import net.minecraft.world.inventory.Slot;
import unified.qol.mixin.ContainerScreenEraAccessor;
import unified.qol.mixin.ContainerScreenSlotsAccessor;

/** 26.3 slot hit testing (MV2.2 adapter): vanilla's own hovered-slot lookup at the event coordinates. */
public final class SlotLookup {
    private SlotLookup() {}

    public static Slot at(ContainerScreenSlotsAccessor screen, double x, double y) {
        return ((ContainerScreenEraAccessor) screen).qolUnified$slotAt(x, y);
    }

    /** Whether vanilla handles the wheel over this slot itself (bundles). */
    public static boolean vanillaWheel(ContainerScreenSlotsAccessor screen, Slot slot) {
        return ((ContainerScreenEraAccessor) screen).qolUnified$itemSlotMouseActions().stream()
                .anyMatch(a -> a.matches(slot));
    }

    /** 26.3 reads slot positions while drawing and hit testing: nothing to rebuild after they change (SA3.2). */
    public static void relayout(ContainerScreenSlotsAccessor screen) {
    }
}
