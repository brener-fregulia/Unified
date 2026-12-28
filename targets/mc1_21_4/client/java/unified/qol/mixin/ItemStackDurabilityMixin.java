package unified.qol.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import unified.qol.feature.itemtooltip.ItemTooltipLines;

/**
 * Enhanced Item Tooltip Mixin T-1 (enhanced-item-tooltip-v1.md §3) in 1.21.4: the second question for advanced
 * tooltips in {@code getTooltipLines} is where vanilla would add its own durability line; ours is added there. A hidden
 * tooltip never gets this far.
 */
@Mixin(ItemStack.class)
abstract class ItemStackDurabilityMixin {
    @Inject(method = "getTooltipLines", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/world/item/TooltipFlag;isAdvanced()Z"))
    private void qolUnified$durability(Item.TooltipContext context, @Nullable Player player, TooltipFlag flag,
            CallbackInfoReturnable<List<Component>> info, @Local List<Component> lines) {
        ItemTooltipLines.durability((ItemStack) (Object) this, true, flag, lines::add);
    }
}
