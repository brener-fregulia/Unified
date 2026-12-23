package unified.client.neoforge.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.client.neoforge.LevelExtraction;

/**
 * Just before the frame's gizmos are handed to the renderer. NeoForge's {@code ExtractLevelRenderStateEvent} comes
 * after that, and its block outline event only while the player looks at a block.
 */
@Mixin(LevelExtractor.class)
abstract class LevelExtractorMixin {
    @Shadow
    private @Nullable ClientLevel level;

    @Inject(method = "extractGizmos()V", at = @At("HEAD"))
    private void unifiedClient$beforeGizmos(CallbackInfo info) {
        if (level != null) {
            LevelExtraction.run(level);
        }
    }
}
