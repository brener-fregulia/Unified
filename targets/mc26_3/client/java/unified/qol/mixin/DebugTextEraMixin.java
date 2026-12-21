package unified.qol.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import unified.qol.core.debug.DebugTint;

/**
 * Enhanced Debug's line colors in the 26.3 F3 overlay (enhanced-debug-v1.md §5.1, MV2.2 adapter): each line is drawn
 * with its entry's tag instead of vanilla's color; untagged lines keep vanilla's. The background boxes are unchanged.
 */
@Mixin(DebugScreenOverlay.class)
abstract class DebugTextEraMixin {
    @WrapOperation(method = "extractLines", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)V"))
    private void qolUnified$tintLine(GuiGraphicsExtractor graphics, Font font, String line, int x, int y, int color,
            boolean shadow, Operation<Void> original) {
        original.call(graphics, font, line, x, y, DebugTint.tint(line, color), shadow);
    }
}
