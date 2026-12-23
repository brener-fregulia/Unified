package unified.optimizations.era;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;

/** FastQuit event pumping before 26.3 (MV2.3 adapter): GLFW events come from one poll. */
public final class SaveFrames {
    private SaveFrames() {}

    /** Lets the system deliver window events, so a window that waits for a save stays responsive. */
    public static void pumpEvents(Minecraft mc) {
        RenderSystem.pollEvents();
    }
}
