package unified.mv1probe;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;

final class EraFramebuffer {
    private EraFramebuffer() {
    }

    static RenderTarget main(Minecraft minecraft) {
        return minecraft.gameRenderer.mainRenderTarget();
    }
}
