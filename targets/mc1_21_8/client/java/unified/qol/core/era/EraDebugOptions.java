package unified.qol.core.era;

import net.minecraft.client.Minecraft;

/** The F3 overlay's state before 1.21.9, which has no F3 + F6 screen (version adapter). */
public final class EraDebugOptions {
    private EraDebugOptions() {
    }

    /** Whether the full F3 overlay is shown. */
    public static boolean f3Visible(Minecraft mc) {
        return mc.getDebugOverlay().showDebugScreen();
    }
}
