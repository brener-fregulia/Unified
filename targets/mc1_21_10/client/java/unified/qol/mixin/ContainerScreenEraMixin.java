package unified.qol.mixin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.qol.feature.inventorysearch.InventorySearchHolder;
import unified.qol.feature.inventorysearch.InventorySearchSession;

/** 1.21.10 join points of Inventory Search Mixin IS-1 (MV2.2 adapter; ContainerScreenSearchMixin holds the session). */
@Mixin(AbstractContainerScreen.class)
abstract class ContainerScreenEraMixin {
    @Shadow
    @Final
    protected AbstractContainerMenu menu;

    // renderSlots does not know the mouse yet: right after its only call instead of at its end.
    @Inject(method = "renderContents(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;renderSlots(Lnet/minecraft/client/gui/GuiGraphics;)V",
            shift = At.Shift.AFTER))
    private void qolUnified$drawSearch(GuiGraphics graphics, int mouseX, int mouseY, float a, CallbackInfo ci) {
        unified.qol.core.gui.ContainerViews.draw((AbstractContainerScreen<?>) (Object) this, graphics, mouseX, mouseY);
        InventorySearchSession session = ((InventorySearchHolder) this).qolUnified$searchSession();
        if (session != null) {
            session.drawSlots(graphics, menu.slots);
        }
    }

    @Inject(method = "renderContents(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", at = @At("TAIL"))
    private void qolUnified$drawSearchWidgets(GuiGraphics graphics, int mouseX, int mouseY, float a,
            CallbackInfo ci) {
        InventorySearchSession session = ((InventorySearchHolder) this).qolUnified$searchSession();
        if (session != null) {
            session.drawWidgets(graphics, mouseX, mouseY, a);
        }
    }
}
