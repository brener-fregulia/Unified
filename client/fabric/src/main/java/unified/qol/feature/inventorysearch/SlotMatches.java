package unified.qol.feature.inventorysearch;

import java.util.BitSet;

/**
 * The result of one query over one {@link SlotSearchIndex} version. Read-only after construction; drawing reads it
 * every frame without allocating. With an empty query nothing is marked, so the screen looks exactly like vanilla.
 */
public final class SlotMatches {
    private final Object query;
    private final boolean active;
    final int version;
    private final BitSet occupied;
    private final BitSet matched;
    private final int count;

    SlotMatches(Object query, boolean active, int version, BitSet occupied, BitSet matched) {
        this.query = query;
        this.active = active;
        this.version = version;
        this.occupied = occupied;
        this.matched = matched;
        this.count = matched.cardinality();
    }

    /** The query these matches are for (compared with {@code equals} to reuse them). */
    public Object query() {
        return query;
    }

    /** The number of occupied slots that match. */
    public int count() {
        return count;
    }

    /** Whether a query is active, so slots are marked at all. */
    public boolean active() {
        return active;
    }

    public boolean isMatch(int index) {
        return matched.get(index);
    }

    /** An occupied slot that does not match while a query is active: drawn dimmed. Empty slots are never dimmed. */
    public boolean isDimmed(int index) {
        return active() && occupied.get(index) && !matched.get(index);
    }
}
