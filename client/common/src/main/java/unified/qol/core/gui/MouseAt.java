package unified.qol.core.gui;

import net.minecraft.client.Minecraft;

/** The mouse in GUI coordinates, as vanilla computes it. */
public final class MouseAt {
    private MouseAt() {
    }

    public static double x(Minecraft mc) {
        return mc.mouseHandler.getScaledXPos(mc.getWindow());
    }

    public static double y(Minecraft mc) {
        return mc.mouseHandler.getScaledYPos(mc.getWindow());
    }
}
