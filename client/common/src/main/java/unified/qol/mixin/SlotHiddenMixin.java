package unified.qol.mixin;

import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import unified.qol.core.gui.ContainerViews;

/**
 * Inventory Tabs SA3.1: a parent storage slot behind a Shulker Box view is inactive, so vanilla neither draws, hovers,
 * tooltips, drags over nor clicks it (26.3 screen lookup and 26.4 slot widgets both ask {@link Slot#isActive()}).
 * Only the client's own slot objects of the shown view are affected; server menus never are.
 */
@Mixin(Slot.class)
abstract class SlotHiddenMixin {
    @Inject(method = "isActive()Z", at = @At("HEAD"), cancellable = true)
    private void qolUnified$hidden(CallbackInfoReturnable<Boolean> result) {
        if (ContainerViews.hidden((Slot) (Object) this)) {
            result.setReturnValue(false);
        }
    }
}
