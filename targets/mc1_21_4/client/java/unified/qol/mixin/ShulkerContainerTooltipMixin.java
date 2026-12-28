package unified.qol.mixin;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.qol.feature.shulkerpreview.ShulkerPreviewSettings.Mode;
import unified.qol.feature.shulkerpreview.ShulkerTooltip;

/**
 * Shulker Preview Mixin SP-3 (shulker-preview-v1.md §6.4) in 1.21.4, where the block writes the "Name x64 / and N more"
 * lines: they are skipped only for a shulker box whose preview is showing.
 */
@Mixin(ShulkerBoxBlock.class)
abstract class ShulkerContainerTooltipMixin {
    @Inject(method = "appendHoverText", at = @At("HEAD"), cancellable = true)
    private void qolUnified$skipDuplicateLines(ItemStack stack, Item.TooltipContext context, List<Component> lines,
            TooltipFlag flag, CallbackInfo ci) {
        if (ShulkerTooltip.mode(stack) != Mode.VANILLA) {
            ci.cancel();
        }
    }
}
