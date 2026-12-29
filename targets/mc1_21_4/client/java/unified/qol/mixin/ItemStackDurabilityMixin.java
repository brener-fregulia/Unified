package unified.qol.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import java.util.ArrayList;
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
 * tooltip never gets this far. The list is remembered where vanilla makes it, not looked up as a local variable:
 * Fabric's game has no variable table, and there its type reads as another one than on NeoForge and Forge.
 */
@Mixin(ItemStack.class)
abstract class ItemStackDurabilityMixin {
    @ModifyExpressionValue(method = "getTooltipLines", at = @At(value = "INVOKE", remap = false,
            target = "Lcom/google/common/collect/Lists;newArrayList()Ljava/util/ArrayList;"))
    private ArrayList<Component> qolUnified$lines(ArrayList<Component> made,
            @Share("lines") LocalRef<ArrayList<Component>> lines) {
        lines.set(made);
        return made;
    }

    @Inject(method = "getTooltipLines", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/world/item/TooltipFlag;isAdvanced()Z"))
    private void qolUnified$durability(Item.TooltipContext context, @Nullable Player player, TooltipFlag flag,
            CallbackInfoReturnable<List<Component>> info, @Share("lines") LocalRef<ArrayList<Component>> lines) {
        ItemTooltipLines.durability((ItemStack) (Object) this, true, flag, lines.get()::add);
    }
}
