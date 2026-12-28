package unified.qol.core.era;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Draws vanilla's F3 overlay under one of Unified's screens (version adapter). */
public final class EraDebugOverlay {
    private EraDebugOverlay() {
    }

    public static void extract(Minecraft mc, GuiGraphicsExtractor g) {
        mc.gui.hud.extractDebugOverlay(g);
    }
}
