package unified.client.forge.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.client.forge.LevelExtraction;

/**
 * Just before the frame's gizmos are handed to the renderer.
 */
@Mixin(LevelExtractor.class)
abstract class LevelGizmosMixin {
    @Shadow
    private @Nullable ClientLevel level;

    @Inject(method = "extractGizmos()V", at = @At("HEAD"))
    private void unifiedClient$beforeGizmos(CallbackInfo info) {
        if (level != null) {
            LevelExtraction.run(level);
        }
    }
}
