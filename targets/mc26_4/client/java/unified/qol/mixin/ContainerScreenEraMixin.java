package unified.qol.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import unified.qol.core.gui.InventoryLayouts;
import unified.qol.feature.inventorysearch.InventorySearchHolder;
import unified.qol.feature.inventorysearch.InventorySearchSession;

/**
 * 26.4 join points of Inventory Search Mixin IS-1 (MV2.2 adapter; ContainerScreenSearchMixin holds the session), and
 * the MV2.1 guard: 26.4 can still treat a press a Unified control handled as a click outside the container, which
 * would drop the carried stack, so over a visible Unified-owned control the click is never "outside".
 */
@Mixin(AbstractContainerScreen.class)
abstract class ContainerScreenEraMixin {
    @Shadow
    protected int leftPos;
    @Shadow
    protected int topPos;
    @Shadow
    @Final
    protected AbstractContainerMenu menu;

    @Inject(method = "hasClickedOutside(DD)Z", at = @At("HEAD"), cancellable = true)
    private void qolUnified$protectControls(double x, double y, CallbackInfoReturnable<Boolean> result) {
        if (InventoryLayouts.overControl((AbstractContainerScreen<?>) (Object) this, x, y)) {
            result.setReturnValue(false);
        }
    }

    @Inject(method = "extractSlots(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("TAIL"))
    private void qolUnified$drawSearch(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        var self = (AbstractContainerScreen<?>) (Object) this;
        if (unified.qol.core.gui.ContainerViews.active(self) != null) {
            graphics.pose().pushMatrix();
            try {
                graphics.pose().translate(leftPos, topPos);
                unified.qol.core.gui.ContainerViews.draw(self, graphics, graphics.mouseX(), graphics.mouseY());
            } finally {
                graphics.pose().popMatrix();
            }
        }
        InventorySearchSession session = ((InventorySearchHolder) this).qolUnified$searchSession();
        if (session != null) {
            // 26.4 restores the screen pose before extracting slot widgets.
            graphics.pose().pushMatrix();
            try {
                graphics.pose().translate(leftPos, topPos);
                session.drawSlots(graphics, menu.slots);
            } finally {
                graphics.pose().popMatrix();
            }
        }
    }

    @Inject(method = "extractContents(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("TAIL"))
    private void qolUnified$drawSearchWidgets(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        InventorySearchSession session = ((InventorySearchHolder) this).qolUnified$searchSession();
        if (session != null) {
            session.drawWidgets(graphics, graphics.mouseX(), graphics.mouseY(),
                    graphics.deltaTracker().getGameTimeDeltaPartialTick(false));
        }
    }
}
