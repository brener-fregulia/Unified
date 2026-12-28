package unified.qol.mixin;

import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.qol.feature.itemtooltip.ItemTooltipLines;

/**
 * Enhanced Item Tooltip Mixin T-3 on 1.21.5, which has no attribute displays: the base attack damage line is written
 * in place of vanilla's; vanilla still decides headers, order and every other line.
 */
@Mixin(ItemStack.class)
abstract class ItemStackAttackDamageMixin {
    @Inject(method = "addModifierTooltip", at = @At("HEAD"), cancellable = true)
    private void qolUnified$attackDamage(Consumer<Component> lines, @Nullable Player player, Holder<Attribute> attribute,
            AttributeModifier modifier, CallbackInfo info) {
        Component line = ItemTooltipLines.attributeLine((ItemStack) (Object) this, player, attribute, modifier);
        if (line != null) {
            lines.accept(line);
            info.cancel();
        }
    }
}
