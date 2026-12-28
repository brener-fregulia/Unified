package unified.test.era;

import net.minecraft.client.gui.GuiGraphics;

/** Layers of a test screen's drawing (version adapter). */
public final class Strata {
    private Strata() {
    }

    /** What follows is drawn over everything before it. */
    public static void next(GuiGraphics g) {
        g.flush();
        g.pose().translate(0, 0, 500);
    }

    /** The cursor in GUI coordinates. */
    public static int[] mouse(net.minecraft.client.Minecraft mc) {
        return new int[] {(int) (mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / mc.getWindow().getScreenWidth()),
                (int) (mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight())};
    }
}
