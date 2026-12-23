package unified.qol.feature.lightoverlay;

/**
 * Original seven-segment digits as rectangles (light-overlay-v1.md §4). A digit fills a box of {@link #WIDTH} by 1;
 * {@code v} grows upwards. Plain Java, no font or texture.
 */
final class LightDigits {
    static final double WIDTH = 0.55;
    static final double GAP = 0.2;
    private static final double STROKE = 0.16;

    /** Segments per digit, bits: top, upper left, upper right, middle, lower left, lower right, bottom. */
    private static final int[] SEGMENTS = {0b1110111, 0b0100100, 0b1011101, 0b1101101, 0b0101110, 0b1101011, 0b1111011,
            0b0100101, 0b1111111, 0b1101111};

    interface Rectangle {
        void add(double u0, double v0, double u1, double v1);
    }

    private LightDigits() {
    }

    /** The width of a light value (0 to 15) in the same units as the height 1. */
    static double width(int value) {
        return value > 9 ? 2 * WIDTH + GAP : WIDTH;
    }

    /** Emits a light value's rectangles, from u = 0 rightwards. */
    static void emit(int value, Rectangle out) {
        if (value > 9) {
            digit(value / 10, 0, out);
            digit(value % 10, WIDTH + GAP, out);
        } else {
            digit(value, 0, out);
        }
    }

    private static void digit(int digit, double u, Rectangle out) {
        int bits = SEGMENTS[digit];
        double right = u + WIDTH;
        double half = STROKE / 2;
        if ((bits & 1) != 0) {
            out.add(u, 1 - STROKE, right, 1);
        }
        if ((bits & 8) != 0) {
            out.add(u, 0.5 - half, right, 0.5 + half);
        }
        if ((bits & 64) != 0) {
            out.add(u, 0, right, STROKE);
        }
        // A side with both halves is one rectangle; the horizontal strokes overlap it in the same color and plane.
        side((bits & 2) != 0, (bits & 16) != 0, u, u + STROKE, out);
        side((bits & 4) != 0, (bits & 32) != 0, right - STROKE, right, out);
    }

    private static void side(boolean upper, boolean lower, double u0, double u1, Rectangle out) {
        if (upper || lower) {
            out.add(u0, lower ? 0 : 0.5, u1, upper ? 1 : 0.5);
        }
    }
}
