package unified.optimizations.era;

import net.minecraft.client.Minecraft;

/** FastQuit event pumping in 1.21.11 (version adapter): the frame of {@code MinecraftAccessor} polls events itself. */
public final class SaveFrames {
    private SaveFrames() {}

    public static void pumpEvents(Minecraft mc) {}
}
