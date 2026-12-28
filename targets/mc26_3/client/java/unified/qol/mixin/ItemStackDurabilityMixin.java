package unified.qol.mixin;

import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.qol.feature.itemtooltip.ItemTooltipLines;

/**
 * Enhanced Item Tooltip Mixin T-1 (enhanced-item-tooltip-v1.md §3): {@code ItemStack.addDetailsToTooltip} checks
 * {@code tooltipFlag.isAdvanced()} once, where vanilla would add its own durability line in F3+H mode; the durability
 * line is added there, in the same place, unless vanilla adds it. Nothing else changes. NeoForge moves that end of the
 * method to {@code addDetailsToTooltipTail}.
 */
@Mixin(ItemStack.class)
abstract class ItemStackDurabilityMixin {
    @Inject(method = {"addDetailsToTooltip", "addDetailsToTooltipTail"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/TooltipFlag;isAdvanced()Z"))
    private void qolUnified$durability(Item.TooltipContext context, TooltipDisplay display, @Nullable Player player,
            TooltipFlag flag, Consumer<Component> builder, CallbackInfo ci) {
        ItemTooltipLines.durability((ItemStack) (Object) this, display.shows(DataComponents.DAMAGE), flag,
                builder);
    }
}
