package unified.client;

import net.minecraft.client.Minecraft;

/** Work queued to the start of the next frame, even when the render thread asks for it. */
public final class NextFrame {
    private NextFrame() {
    }

    public static void run(Minecraft minecraft, Runnable work) {
        minecraft.schedule(work);
    }
}
