package unified.qol.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.enchantment.Enchantment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import unified.qol.feature.itemtooltip.ItemTooltipLines;

/**
 * Enhanced Item Tooltip Mixin T-3 (enhanced-item-tooltip-v1.md §4, ET1.1): the single {@code Enchantment.getFullname}
 * call of the enchanting table's offer tooltip, the clue that vanilla wraps in "%s . . . ?". Only the enchantment name
 * and level change, through the same formatter as item tooltips; the clue the server sent, the uncertainty suffix, the
 * costs, availability, colours and translations stay vanilla's, and hidden offers (no clue) are never reached.
 * 26.3 builds the clue in {@code extractRenderState} (MV2.2 adapter).
 */
@Mixin(EnchantmentScreen.class)
abstract class EnchantmentScreenClueMixin {
    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/enchantment/Enchantment;getFullname(Lnet/minecraft/core/Holder;I)Lnet/minecraft/network/chat/Component;"))
    private Component qolUnified$clueLevel(Holder<Enchantment> enchantment, int level, Operation<Component> original) {
        return ItemTooltipLines.enchantment(enchantment, level, original.call(enchantment, level));
    }
}
