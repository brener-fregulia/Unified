package unified.qol.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The field of view vanilla computes for a frame (1.21.1). */
@Mixin(GameRenderer.class)
public interface GameRendererFovAccessor {
    @Invoker("getFov")
    double qolUnified$fov(Camera camera, float partialTick, boolean useFovSetting);
}
