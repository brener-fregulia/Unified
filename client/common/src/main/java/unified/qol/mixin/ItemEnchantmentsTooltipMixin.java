package unified.qol.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import unified.qol.feature.itemtooltip.ItemTooltipLines;

/**
 * Enhanced Item Tooltip Mixin T-2 (enhanced-item-tooltip-v1.md §4): both {@code Enchantment.getFullname} calls of
 * {@code ItemEnchantments.addToTooltip} (the enchantments in the tooltip-order tag, then the others), so only item and
 * enchanted-book tooltips change, in vanilla's order. The enchanting table's offer clue is T-3
 * ({@code EnchantmentScreenClueMixin}); the anvil keeps its own text.
 */
@Mixin(ItemEnchantments.class)
abstract class ItemEnchantmentsTooltipMixin {
    @WrapOperation(method = "addToTooltip", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/enchantment/Enchantment;getFullname(Lnet/minecraft/core/Holder;I)Lnet/minecraft/network/chat/Component;"))
    private Component qolUnified$maxLevel(Holder<Enchantment> enchantment, int level, Operation<Component> original) {
        return ItemTooltipLines.enchantment(enchantment, level, original.call(enchantment, level));
    }
}
