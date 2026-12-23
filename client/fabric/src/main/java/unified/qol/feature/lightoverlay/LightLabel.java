package unified.qol.feature.lightoverlay;

/**
 * One light reading packed in an int: the space inside its section, both light values, the height of the surface it is
 * drawn on (sixteenths above the block below the space) and the spawn-surface hint. Plain Java.
 */
final class LightLabel {
    /** Two blocks: the block below the space plus thin layers inside it. */
    static final int MAX_HEIGHT = 31;

    private LightLabel() {
    }

    static int pack(int x, int y, int z, int block, int sky, int height, boolean hint) {
        return x & 15 | (y & 15) << 4 | (z & 15) << 8 | (block & 15) << 12 | (sky & 15) << 16
                | Math.clamp(height, 0, MAX_HEIGHT) << 20 | (hint ? 1 << 25 : 0);
    }

    static int x(int label) {
        return label & 15;
    }

    static int y(int label) {
        return label >> 4 & 15;
    }

    static int z(int label) {
        return label >> 8 & 15;
    }

    static int block(int label) {
        return label >> 12 & 15;
    }

    static int sky(int label) {
        return label >> 16 & 15;
    }

    static int height(int label) {
        return label >> 20 & 31;
    }

    static boolean hint(int label) {
        return (label >> 25 & 1) != 0;
    }
}
