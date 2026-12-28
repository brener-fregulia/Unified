package unified.qol.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.qol.core.era.LevelExtraction;

/** Fabric API has no world render events for 1.21.9: the same moment, after the block outline was read. */
@Mixin(LevelRenderer.class)
abstract class LevelExtractionMixin {
    @Shadow
    private ClientLevel level;

    @Inject(method = "extractBlockOutline(Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/state/LevelRenderState;)V",
            at = @At("RETURN"))
    private void qolUnified$afterBlockOutline(Camera camera, LevelRenderState state, CallbackInfo ci) {
        if (level != null) {
            LevelExtraction.run(level);
        }
    }
}
