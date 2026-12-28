package unified.qol.core.era;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The GUI's own transform and layers (version adapter). */
public final class EraPose {
    private EraPose() {
    }

    /** Until {@link #pop}, (0, 0) is at (x, y) and everything is {@code scale} times as large. */
    public static void push(GuiGraphicsExtractor g, float x, float y, float scale) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
    }

    public static void pop(GuiGraphicsExtractor g) {
        g.pose().popMatrix();
    }

    /** What follows is drawn over everything before it, items included. */
    public static void nextLayer(GuiGraphicsExtractor g) {
        g.nextStratum();
    }
}
