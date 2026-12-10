package unified.qol.feature.inventorysearch;

import java.util.Arrays;
import java.util.BitSet;

/**
 * Which slots a query marks, and how (US2.2): depth 0 is a direct match (the slot's own item), depth 1 or more a match
 * only inside the slot's container item, at the smallest depth found. Filled by a matcher; read by {@link SlotMatches}.
 */
public final class SlotMarks {
    public static final int NONE = -1;

    private final int[] depth;

    public SlotMarks(int size) {
        depth = new int[size];
        Arrays.fill(depth, NONE);
    }

    /** Direct matches only (V1 and US2.1 matchers). */
    public static SlotMarks direct(int size, BitSet matched) {
        SlotMarks marks = new SlotMarks(size);
        matched.stream().filter(i -> i < size).forEach(i -> marks.mark(i, 0));
        return marks;
    }

    /** Records a match of slot {@code slot} at {@code depth}; the smallest depth wins. */
    public void mark(int slot, int depth) {
        int current = this.depth[slot];
        if (current == NONE || depth < current) {
            this.depth[slot] = depth;
        }
    }

    public int size() {
        return depth.length;
    }

    /** The smallest matching depth of slot {@code slot}, or {@link #NONE}. */
    public int depth(int slot) {
        return slot >= 0 && slot < depth.length ? depth[slot] : NONE;
    }

    public boolean any() {
        for (int d : depth) {
            if (d != NONE) {
                return true;
            }
        }
        return false;
    }
}
