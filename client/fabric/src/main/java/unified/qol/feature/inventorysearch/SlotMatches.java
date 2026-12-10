package unified.qol.feature.inventorysearch;

import java.util.BitSet;

/**
 * The result of one query over one {@link SlotSearchIndex} version. Read-only after construction; drawing reads it
 * every frame without allocating. With an empty query nothing is marked, so the screen looks exactly like vanilla.
 *
 * <p>Since US2.2 a slot matches directly (its own item, depth 0) or only through the items inside its container item
 * (the smallest depth found). {@link #count} is the number of matching visible slots: a container holding several
 * matching items counts once.
 */
public final class SlotMatches {
    private final Object query;
    private final boolean active;
    final int version;
    private final BitSet occupied;
    private final int[] depth;
    private final int count;

    SlotMatches(Object query, boolean active, int version, BitSet occupied, SlotMarks marks) {
        this.query = query;
        this.active = active;
        this.version = version;
        this.occupied = occupied;
        this.depth = new int[occupied.length()];
        int n = 0;
        for (int i = 0; i < depth.length; i++) {
            depth[i] = occupied.get(i) ? marks.depth(i) : SlotMarks.NONE;
            if (depth[i] != SlotMarks.NONE) {
                n++;
            }
        }
        this.count = n;
    }

    /** The query these matches are for (compared with {@code equals} to reuse them). */
    public Object query() {
        return query;
    }

    /** The number of occupied slots that match, directly or through their contents. */
    public int count() {
        return count;
    }

    /** Whether a query is active, so slots are marked at all. */
    public boolean active() {
        return active;
    }

    /** The slot matches, directly or through its contents. */
    public boolean isMatch(int index) {
        return depth(index) != SlotMarks.NONE;
    }

    /** The slot's own item matches (yellow frame); takes precedence over its contents. */
    public boolean isDirect(int index) {
        return depth(index) == 0;
    }

    /** The smallest depth of a matching item inside the slot's container (1 or more), or 0 when none. */
    public int nestedDepth(int index) {
        int d = depth(index);
        return d > 0 ? d : 0;
    }

    private int depth(int index) {
        return index >= 0 && index < depth.length ? depth[index] : SlotMarks.NONE;
    }

    /** An occupied slot that does not match while a query is active: drawn dimmed. Empty slots are never dimmed. */
    public boolean isDimmed(int index) {
        return active() && occupied.get(index) && !isMatch(index);
    }
}
