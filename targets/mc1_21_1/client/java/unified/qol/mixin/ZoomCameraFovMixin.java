package unified.qol.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import unified.qol.feature.zoom.ZoomHooks;

/**
 * Zoom (zoom-v1.md §6, Q-Z9) on 1.21.1, where GameRenderer computes both FOVs: only the world's, which uses the
 * player's FOV option, is divided. The hand keeps its own FOV. Panoramic captures are left alone.
 */
@Mixin(GameRenderer.class)
abstract class ZoomCameraFovMixin {
    @Shadow
    public abstract boolean isPanoramicMode();

    @ModifyReturnValue(method = "getFov(Lnet/minecraft/client/Camera;FZ)D", at = @At("RETURN"))
    private double qolUnified$zoom(double fov, Camera camera, float partialTick, boolean useFovOption) {
        return isPanoramicMode() || !useFovOption ? fov : ZoomHooks.fov((float) fov);
    }
}
