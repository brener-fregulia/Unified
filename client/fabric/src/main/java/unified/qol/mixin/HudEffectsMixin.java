package unified.qol.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import unified.qol.feature.effecthud.EffectHudRenderer;

/**
 * Effect HUD Mixin (effect-hud-v1.md §5): {@code Hud.extractEffects} draws each shown effect's icon with the only
 * tinted {@code blitSprite} call of the method (the backgrounds use the untinted one). The call is made unchanged, then
 * the panel is decorated; panels vanilla skips (hidden icons, a screen that shows effects) are never reached.
 */
@Mixin(Hud.class)
abstract class HudEffectsMixin {
    @WrapOperation(method = "extractEffects", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V"))
    private void qolUnified$decorateEffect(GuiGraphicsExtractor graphics, RenderPipeline pipeline, Identifier sprite,
            int x, int y, int width, int height, int color, Operation<Void> original,
            @Local MobEffectInstance instance) {
        original.call(graphics, pipeline, sprite, x, y, width, height, color);
        EffectHudRenderer.decorate(graphics, instance, x - 3, y - 3);
    }
}
