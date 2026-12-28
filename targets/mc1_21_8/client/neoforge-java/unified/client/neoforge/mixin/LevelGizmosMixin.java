package unified.client.neoforge.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.client.neoforge.LevelExtraction;

/**
 * After the frame's camera and visible sections are set up and before anything is drawn: where Fabric's event is on
 * 1.21.8, which has no step that extracts a frame.
 */
@Mixin(LevelRenderer.class)
abstract class LevelGizmosMixin {
    @Shadow
    private @Nullable ClientLevel level;

    @Inject(method = "setupRender", at = @At("RETURN"))
    private void unifiedClient$afterSetup(CallbackInfo info) {
        if (level != null) {
            LevelExtraction.run(level);
        }
    }
}
