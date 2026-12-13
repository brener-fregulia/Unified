package unified.qol.core.gui;

import net.minecraft.world.inventory.Slot;
import unified.qol.mixin.ContainerScreenSlotsAccessor;

/** 26.4 hit testing uses the widgets at the event coordinates, even between rendered frames. */
public final class SlotLookup {
    private SlotLookup() {}

    public static Slot at(ContainerScreenSlotsAccessor screen, double x, double y) {
        for (var group : screen.qolUnified$groups()) {
            for (var widget : group.children()) {
                if (widget.isActive() && widget.isMouseOver(x, y)) {
                    return widget.slot();
                }
            }
        }
        return null;
    }
}
