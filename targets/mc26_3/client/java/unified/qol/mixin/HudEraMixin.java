package unified.qol.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.qol.feature.armorhud.ArmorHudRenderer;
import unified.qol.feature.effecthud.EffectHudRenderer;
import unified.qol.feature.foodhud.FoodHudRenderer;
import unified.qol.feature.zoom.ZoomHooks;

/**
 * 26.3 HUD join points whose descriptors name the GUI pipeline type or the hotbar delta tracker (MV2.2 adapter).
 * Armor HUD (armor-hud-v1.md §4): after {@code extractItemHotbar}. Effect HUD (effect-hud-v1.md §5): the only tinted
 * {@code blitSprite} of {@code extractEffects}. Food HUD M-1/M-2 (food-hud-v1.md §5.2): the first sprite per hunger
 * icon and the single sprite of {@code extractHeart}; HudFoodMixin and HudHeartsMixin hold the rest. Vanilla drawing
 * is unchanged.
 */
@Mixin(Hud.class)
abstract class HudEraMixin {
    @Shadow
    private Player getCameraPlayer() {
        throw new AssertionError("shadowed");
    }

    @Inject(method = "extractItemHotbar", at = @At("RETURN"))
    private void qolUnified$drawHotbarExtras(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        ArmorHudRenderer.render(graphics, getCameraPlayer());
        ZoomHooks.renderLock(graphics);
    }

    @WrapOperation(method = "extractEffects", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V"))
    private void qolUnified$decorateEffect(GuiGraphicsExtractor graphics, RenderPipeline pipeline, Identifier sprite,
            int x, int y, int width, int height, int color, Operation<Void> original,
            @Local MobEffectInstance instance) {
        original.call(graphics, pipeline, sprite, x, y, width, height, color);
        EffectHudRenderer.decorate(graphics, instance, x - 3, y - 3);
    }

    @WrapOperation(method = "extractFood", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void qolUnified$recordFoodIcon(GuiGraphicsExtractor graphics, RenderPipeline pipeline, Identifier sprite,
            int x, int y, int width, int height, Operation<Void> original) {
        original.call(graphics, pipeline, sprite, x, y, width, height);
        FoodHudRenderer.recordFoodIcon(y);
    }

    @WrapOperation(method = "extractHeart", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void qolUnified$recordHeart(GuiGraphicsExtractor graphics, RenderPipeline pipeline, Identifier sprite,
            int x, int y, int width, int height, Operation<Void> original) {
        original.call(graphics, pipeline, sprite, x, y, width, height);
        FoodHudRenderer.recordHeartSprite(sprite, x, y);
    }
}
