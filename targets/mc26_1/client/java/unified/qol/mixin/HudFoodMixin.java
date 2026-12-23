package unified.qol.mixin;

import unified.qol.feature.foodhud.FoodHudRenderer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Gui;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Food HUD Mixin M-1 (food-hud-v1.md §5.2): records where {@code Gui.extractFood} drew each hunger icon, including
 * its shake offset, and draws the overlays on top when the method returns.
 * The sprite join point is version-specific (HudEraMixin, MV2.2). Vanilla drawing is unchanged.
 */
@Mixin(Gui.class)
abstract class HudFoodMixin {
    @Inject(method = "extractFood", at = @At("HEAD"))
    private void qolUnified$beginFood(GuiGraphicsExtractor graphics, Player player, int y, int right,
            CallbackInfo ci) {
        FoodHudRenderer.beginFood();
    }

    @Inject(method = "extractFood", at = @At("RETURN"))
    private void qolUnified$endFood(GuiGraphicsExtractor graphics, Player player, int y, int right,
            CallbackInfo ci) {
        FoodHudRenderer.endFood(graphics, player, y, right);
    }
}
