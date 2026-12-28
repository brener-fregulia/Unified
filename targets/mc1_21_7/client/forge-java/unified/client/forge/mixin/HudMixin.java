package unified.client.forge.mixin;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.client.forge.ForgeHud;

/** The place of the HUD layer Forge offers from 58 on: after the boss bars, before the sleep overlay. */
@Mixin(Gui.class)
abstract class HudMixin {
    @Inject(method = "renderSleepOverlay", at = @At("HEAD"))
    private void unifiedClient$drawHud(GuiGraphics graphics, DeltaTracker delta, CallbackInfo info) {
        ForgeHud.draw(graphics, delta);
    }
}
