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
 * Food HUD Mixin M-2 (food-hud-v1.md §5.2): records where {@code Gui.extractHearts} drew each heart container,
 * including shake and regeneration offsets, and draws the health preview on top when the method returns.
 *
 * <p>Positions are read from the single sprite call in {@code Gui.extractHeart}, which never sees
 * {@code Gui.HeartType} (not accessible from here); container sprites are recognised by their vanilla id. Only calls
 * made while {@code extractHearts} runs are recorded.
 * The sprite join point is version-specific (HudEraMixin, MV2.2). Vanilla drawing is unchanged.
 */
@Mixin(Gui.class)
abstract class HudHeartsMixin {
    @Inject(method = "extractHearts", at = @At("HEAD"))
    private void qolUnified$beginHearts(GuiGraphicsExtractor graphics, Player player, int left, int top,
            int rowHeight, int regenerationIndex, float maxHealth, int health, int displayHealth, int absorption,
            boolean blinking, CallbackInfo ci) {
        FoodHudRenderer.beginHearts();
    }

    @Inject(method = "extractHearts", at = @At("RETURN"))
    private void qolUnified$endHearts(GuiGraphicsExtractor graphics, Player player, int left, int top,
            int rowHeight, int regenerationIndex, float maxHealth, int health, int displayHealth, int absorption,
            boolean blinking, CallbackInfo ci) {
        FoodHudRenderer.endHearts(graphics, player, left, top, rowHeight);
    }
}
