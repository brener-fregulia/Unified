package unified.qol.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import org.apache.commons.lang3.function.TriConsumer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import unified.qol.core.era.EraAttributes;
import unified.qol.feature.itemtooltip.ItemTooltipLines;

/**
 * Enhanced Item Tooltip Mixin T-3 (enhanced-item-tooltip-v1.md §10): the {@code forEachModifier} call of
 * {@code ItemStack.addAttributeTooltips} passes each modifier's display through
 * {@link ItemTooltipLines#attributeLine}, which may swap the base attack damage line's display for vanilla's own
 * override display; vanilla still decides headers, order and every other line.
 */
@Mixin(ItemStack.class)
abstract class ItemStackAttackDamageMixin {
    @WrapOperation(method = "addAttributeTooltips", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;forEachModifier(Lnet/minecraft/world/entity/EquipmentSlotGroup;Lorg/apache/commons/lang3/function/TriConsumer;)V"))
    private void qolUnified$attackDamage(ItemStack stack, EquipmentSlotGroup slot,
            TriConsumer<Holder<Attribute>, AttributeModifier, ItemAttributeModifiers.Display> consumer,
            Operation<Void> original, @Local(argsOnly = true) @Nullable Player player) {
        original.call(stack, slot, (TriConsumer<Holder<Attribute>, AttributeModifier, ItemAttributeModifiers.Display>)
                (attribute, modifier, display) -> consumer.accept(attribute, modifier,
                        EraAttributes.display(attribute, modifier, display,
                                (a, m) -> ItemTooltipLines.attributeLine(stack, player, a, m))));
    }
}
