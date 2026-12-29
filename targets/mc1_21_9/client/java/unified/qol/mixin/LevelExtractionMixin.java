package unified.qol.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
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

    @Inject(method = "extractBlockOutline", at = @At("RETURN")) // Forge gives the method one more parameter
    private void qolUnified$afterBlockOutline(CallbackInfo ci) {
        if (level != null) {
            LevelExtraction.run(level);
        }
    }
}
