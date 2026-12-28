package unified.qol.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.debug.DebugRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.qol.core.era.EraWorldQuads;

/** Light Overlay on 1.21.10 (light-overlay-v1.md §5): its rectangles join vanilla's opaque debug drawing. */
@Mixin(DebugRenderer.class)
abstract class WorldQuadsMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void qolUnified$worldQuads(PoseStack poses, Frustum frustum, MultiBufferSource.BufferSource buffers,
            double cameraX, double cameraY, double cameraZ, boolean translucent, CallbackInfo ci) {
        if (!translucent) {
            EraWorldQuads.draw(poses, buffers, cameraX, cameraY, cameraZ);
        }
    }
}
