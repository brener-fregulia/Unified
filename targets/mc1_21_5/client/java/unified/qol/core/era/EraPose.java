package unified.qol.core.era;

import net.minecraft.client.gui.GuiGraphics;

/** The GUI's own transform and layers (1.21.5: depth decides, not order). */
public final class EraPose {
    /** Above vanilla's items (up to 232) and tooltips (400); a frame's few layers stay far from the limit of 10000. */
    private static final float LAYER = 500;

    private EraPose() {
    }

    /** Until {@link #pop}, (0, 0) is at (x, y) and everything is {@code scale} times as large. */
    public static void push(GuiGraphics g, float x, float y, float scale) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
    }

    public static void pop(GuiGraphics g) {
        g.pose().popPose();
    }

    /** What follows is drawn over everything before it, items included, until the surrounding transform ends. */
    public static void nextLayer(GuiGraphics g) {
        g.flush();
        g.pose().translate(0, 0, LAYER);
    }
}
