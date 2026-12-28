package unified.qol.mixin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.qol.core.era.EraTooltip;

/** Draws Unified's tooltip over the finished screen, as Minecraft itself does since 1.21.6. */
@Mixin(Screen.class)
abstract class LateTooltipMixin {
    @Inject(method = "renderWithTooltip", at = @At("TAIL"))
    private void qolUnified$lateTooltip(GuiGraphics graphics, int mouseX, int mouseY, float partialTick,
            CallbackInfo info) {
        EraTooltip.draw(graphics);
    }
}
