package unified.client.neoforge.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.neoforge.common.util.AttributeTooltipContext;
import net.neoforged.neoforge.common.util.AttributeUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import unified.qol.feature.itemtooltip.ItemTooltipLines;

/**
 * NeoForge writes attribute lines itself and ignores the display that the shared {@code ItemStackAttackDamageMixin}
 * replaces. The enhanced base damage takes the place of its line here; NeoForge's advanced details stay after it.
 */
@Mixin(AttributeUtil.class)
abstract class AttackDamageLineMixin {
    @WrapOperation(method = "applyTextFor", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/attributes/Attribute;toBaseComponent(DDZLnet/minecraft/world/item/TooltipFlag;)Lnet/minecraft/network/chat/MutableComponent;"))
    private static MutableComponent unifiedClient$attackDamage(Attribute attribute, double value, double entityBase,
            boolean merged, TooltipFlag flag, Operation<MutableComponent> original,
            @Local(argsOnly = true) ItemStack stack, @Local(argsOnly = true) AttributeTooltipContext context) {
        MutableComponent line = original.call(attribute, value, entityBase, merged, flag);
        if (merged || attribute != Attributes.ATTACK_DAMAGE.value()) {
            return line;
        }
        Component enhanced = ItemTooltipLines.loaderAttackDamage(stack, context.player(), value);
        if (enhanced == null) {
            return line;
        }
        MutableComponent result = enhanced.copy();
        line.getSiblings().forEach(result::append);
        return result;
    }
}
