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
    private final SlotMarks marks;
    private final Totals totals;

    public record Totals(long direct, long nested, long stacks, int containers, boolean partial) {
        public long units() {
            return add(direct, nested);
        }

        static long add(long a, long b) {
            return a > Long.MAX_VALUE - b ? Long.MAX_VALUE : a + b;
        }
    }
    private final int count;

    SlotMatches(Object query, boolean active, int version, BitSet occupied, SlotMarks marks, int[] quantities) {
        this.query = query;
        this.active = active;
        this.version = version;
        this.occupied = occupied;
        this.marks = marks;
        int n = 0;
        long direct = 0, nested = 0, stacks = 0;
        int containers = 0;
        boolean partial = false;
        for (int i = occupied.nextSetBit(0); i >= 0; i = occupied.nextSetBit(i + 1)) {
            partial |= marks.partial(i);
            if (isMatch(i)) n++;
            if (isDirect(i)) {
                direct += quantities[i]; // int count × at most Integer.MAX_VALUE slots fits in long
                stacks++;
            }
            long units = marks.units(i);
            if (units > 0) {
                containers++;
                partial |= nested > Long.MAX_VALUE - units;
                nested = Totals.add(nested, units);
                stacks += marks.stacks(i);
            }
        }
        count = n;
        totals = new Totals(direct, nested, stacks, containers, partial || direct > Long.MAX_VALUE - nested);
    }

    SlotMatches recount(int[] quantities) {
        return new SlotMatches(query, active, version, occupied, marks, quantities);
    }

    public Totals totals() {
        return totals;
    }

    public long inside(int slot) {
        return slot >= 0 && occupied.get(slot) ? marks.units(slot) : 0;
    }

    public boolean partial(int slot) {
        return slot >= 0 && occupied.get(slot) && marks.partial(slot);
    }

    public int branchDepth(int slot, int branch) {
        return slot >= 0 && occupied.get(slot) ? marks.branchDepth(slot, branch) : SlotMarks.NONE;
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
        return index >= 0 && occupied.get(index) ? marks.depth(index) : SlotMarks.NONE;
    }

    /** An occupied slot that does not match while a query is active: drawn dimmed. Empty slots are never dimmed. */
    public boolean isDimmed(int index) {
        return active() && occupied.get(index) && !isMatch(index);
    }
}
