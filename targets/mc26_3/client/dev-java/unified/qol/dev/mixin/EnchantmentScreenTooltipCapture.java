package unified.qol.dev.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import unified.qol.dev.EnchantingOfferTooltip;

/**
 * Development-only (Enhanced Item Tooltip game test, ET1.1): records the offer tooltip the enchanting table hands to
 * the renderer, exactly as built, so the test reads the real lines and their styles. Never in production artifacts.
 */
@Mixin(EnchantmentScreen.class)
abstract class EnchantmentScreenTooltipCapture {
    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;setComponentTooltipForNextFrame(Lnet/minecraft/client/gui/Font;Ljava/util/List;II)V"))
    private void qolDev$capture(GuiGraphicsExtractor graphics, Font font, List<Component> lines, int x, int y,
            Operation<Void> original) {
        EnchantingOfferTooltip.record(lines);
        original.call(graphics, font, lines, x, y);
    }
}
