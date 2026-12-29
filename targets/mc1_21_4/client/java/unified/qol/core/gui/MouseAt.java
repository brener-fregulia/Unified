package unified.qol.core.gui;

import net.minecraft.client.Minecraft;

/** The mouse in GUI coordinates, as vanilla computes it. */
public final class MouseAt {
    private MouseAt() {
    }

    public static double x(Minecraft mc) {
        return mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / mc.getWindow().getScreenWidth();
    }

    public static double y(Minecraft mc) {
        return mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight();
    }
}
