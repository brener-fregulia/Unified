package unified.qol.feature.inventorysearch;

import java.util.Arrays;
import java.util.BitSet;
import java.util.List;

/**
 * Which slots a query marks, and how (US2.2): depth 0 is a direct match (the slot's own item), depth 1 or more a match
 * only inside the slot's container item, at the smallest depth found. Filled by a matcher; read by {@link SlotMatches}.
 */
public final class SlotMarks {
    public static final int NONE = -1;

    private final int[] depth;
    private final Inside[] inside;

    /** Occurrence numbers are local to the flattened DFS of one root. Branches are occupied preview cells. */
    private static final class Inside {
        final BitSet seen = new BitSet();
        final int[] depths;
        final boolean partial;
        long units;

        Inside(SlotItem<?> root) {
            partial = root.partial();
            depths = new int[root.contents().size()];
            Arrays.fill(depths, NONE);
        }
    }

    static SlotMarks forItems(List<? extends SlotItem<?>> slots) {
        SlotMarks marks = new SlotMarks(slots.size());
        for (int i = 0; i < slots.size(); i++) {
            var root = slots.get(i);
            if (root != null && (root.partial() || !root.contents().isEmpty())) marks.inside[i] = new Inside(root);
        }
        return marks;
    }

    void occurrence(int slot, int ordinal, SlotItem<?> root) {
        if (ordinal < 0) {
            mark(slot, 0);
            return;
        }
        Inside result = inside[slot];
        if (result.seen.get(ordinal)) return; // V1 and Unified may both match this occurrence.
        result.seen.set(ordinal);
        var child = root.contents().get(ordinal);
        mark(slot, child.depth());
        // At most 2048 positive int counts per root.
        result.units += child.units();
        int previous = result.depths[child.branch()];
        int relative = child.depth() - 1;
        if (previous == NONE || relative < previous) result.depths[child.branch()] = relative;
    }

    long units(int slot) {
        return inside[slot] == null ? 0 : inside[slot].units;
    }

    int stacks(int slot) {
        return inside[slot] == null ? 0 : inside[slot].seen.cardinality();
    }

    boolean partial(int slot) {
        return inside[slot] != null && inside[slot].partial;
    }

    int branchDepth(int slot, int branch) {
        Inside result = inside[slot];
        return result == null || branch < 0 || branch >= result.depths.length ? NONE : result.depths[branch];
    }

    public SlotMarks(int size) {
        inside = new Inside[size];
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
