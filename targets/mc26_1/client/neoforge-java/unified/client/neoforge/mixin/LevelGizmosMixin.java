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
 * After the block outline is extracted, whether or not the player looks at a block: where Fabric's event is on 26.1,
 * while the frame's gizmos are still collected. NeoForge's block outline event needs a targeted block.
 */
@Mixin(LevelRenderer.class)
abstract class LevelGizmosMixin {
    @Shadow
    private @Nullable ClientLevel level;

    @Inject(method = "extractBlockOutline", at = @At("RETURN"))
    private void unifiedClient$beforeGizmos(CallbackInfo info) {
        if (level != null) {
            LevelExtraction.run(level);
        }
    }
}
