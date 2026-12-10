package unified.qol.mixin;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.qol.feature.armorhud.ArmorHudRenderer;

/**
 * Armor HUD Mixin (armor-hud-v1.md §4): after {@code Hud.extractItemHotbar} draws the hotbar and offhand slot, draw the
 * armor strip beside it. The method runs only when vanilla shows the item hotbar (not with the HUD hidden, not in
 * spectator mode), so Armor HUD follows the same rules. Vanilla drawing is unchanged.
 */
@Mixin(Hud.class)
abstract class HudArmorMixin {
    @Shadow
    private Player getCameraPlayer() {
        throw new AssertionError("shadowed");
    }

    @Inject(method = "extractItemHotbar", at = @At("RETURN"))
    private void qolUnified$drawArmor(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        ArmorHudRenderer.render(graphics, getCameraPlayer());
    }
}
