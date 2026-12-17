package unified.qol.core.era;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.BundleMouseActions;
import net.minecraft.world.inventory.Slot;
import unified.qol.mixin.ContainerScreenEraAccessor;
import unified.qol.mixin.ContainerScreenSlotsAccessor;

/** 26.4 slot hit testing (MV2.2 adapter): the active slot widgets at the event coordinates, even between frames. */
public final class SlotLookup {
    private SlotLookup() {}

    public static Slot at(ContainerScreenSlotsAccessor screen, double x, double y) {
        for (var group : ((ContainerScreenEraAccessor) screen).qolUnified$groups()) {
            for (var widget : group.children()) {
                if (widget.isActive() && widget.isMouseOver(x, y)) {
                    return widget.slot();
                }
            }
        }
        return null;
    }

    /** Whether vanilla handles the wheel over this slot itself (bundles). */
    public static boolean vanillaWheel(ContainerScreenSlotsAccessor screen, Slot slot) {
        return new BundleMouseActions(Minecraft.getInstance()).matches(slot);
    }

    /** 26.4 builds slot widgets from slot positions at init: rebuild them after the positions change (SA3.2). */
    public static void relayout(ContainerScreenSlotsAccessor screen) {
        ((ContainerScreenEraAccessor) screen).qolUnified$updateSlotWidgets();
    }
}
