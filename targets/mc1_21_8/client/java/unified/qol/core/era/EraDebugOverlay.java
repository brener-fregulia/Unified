package unified.qol.core.era;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** Draws vanilla's F3 overlay under one of Unified's screens (version adapter). */
public final class EraDebugOverlay {
    private EraDebugOverlay() {
    }

    public static void extract(Minecraft mc, GuiGraphics g) {
        if (mc.gui.getDebugOverlay().showDebugScreen()) {
            mc.gui.getDebugOverlay().render(g);
        }
    }
}
