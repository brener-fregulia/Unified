package unified.qol.core.era;

import net.minecraft.util.FastColor;

/** Vanilla's color arithmetic under the name it has since 1.21.2 (1.21.1). */
public final class ARGB {
    private ARGB() {
    }

    public static int color(int alpha, int rgb) {
        return FastColor.ARGB32.color(alpha, rgb);
    }

    public static int colorFromFloat(float alpha, float red, float green, float blue) {
        return FastColor.ARGB32.colorFromFloat(alpha, red, green, blue);
    }
}
