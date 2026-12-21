package unified.qol.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.datafixers.util.Pair;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.debug.DebugGroupContents;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import unified.qol.core.debug.DebugTint;

/**
 * Enhanced Debug's text colors in a 26.4 F3 group (enhanced-debug-v1.md §5.1, MV2.2 adapter): fact names, the plain
 * parts of fact values and lines are drawn with their entry's tag instead of vanilla's color; values the game styles
 * itself (white numbers) and untagged text keep vanilla's colors. Titles, accent bars, backgrounds and custom
 * renderers are unchanged.
 */
@Mixin(DebugGroupContents.class)
abstract class DebugTextEraMixin {
    @WrapOperation(method = "extract", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)V"))
    private void qolUnified$tintFactName(GuiGraphicsExtractor graphics, Font font, String text, int x, int y,
            int color, boolean shadow, Operation<Void> original, @Local Pair<String, Component> fact) {
        original.call(graphics, font, text, x, y, DebugTint.tint(fact.getFirst(), color), shadow);
    }

    @WrapOperation(method = "extract", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V"))
    private void qolUnified$tintFactValue(GuiGraphicsExtractor graphics, Font font, Component value, int x, int y,
            int color, boolean shadow, Operation<Void> original) {
        original.call(graphics, font, value, x, y, DebugTint.tint(value, color), shadow);
    }

    @WrapOperation(method = "extract", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)V"))
    private void qolUnified$tintLine(GuiGraphicsExtractor graphics, Font font, String line, int x, int y, int color,
            boolean shadow, Operation<Void> original) {
        original.call(graphics, font, line, x, y, DebugTint.tint(line, color), shadow);
    }
}
