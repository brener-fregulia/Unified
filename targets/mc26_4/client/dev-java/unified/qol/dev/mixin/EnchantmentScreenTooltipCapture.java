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
    @WrapOperation(method = "getTooltip", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/chat/CommonComponents;joinLines(Ljava/util/Collection;)Lnet/minecraft/network/chat/Component;"))
    private Component qolDev$capture(java.util.Collection<Component> costs, Operation<Component> original,
            @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) int index,
            @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) Component clue) {
        if (index == EnchantingOfferTooltip.requested) {
            var lines = new java.util.ArrayList<Component>();
            lines.add(clue);
            lines.add(net.minecraft.network.chat.CommonComponents.EMPTY);
            lines.addAll(costs);
            EnchantingOfferTooltip.record(lines);
        }
        return original.call(costs);
    }
}
