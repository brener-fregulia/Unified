package unified.optimizations.era;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import unified.optimizations.mixin.MinecraftAccessor;

/** FastQuit event pumping as vanilla's own save wait does it on 26.3 and 26.4 (MV2.3 adapter). */
public final class SaveFrames {
    private SaveFrames() {}

    /** Lets the system deliver window events, so a window that waits for a save stays responsive. */
    public static void pumpEvents(Minecraft mc) {
        RenderSystem.pumpEvents(((MinecraftAccessor) mc).unifiedOptimizations$sdlEventHandler());
    }
}
