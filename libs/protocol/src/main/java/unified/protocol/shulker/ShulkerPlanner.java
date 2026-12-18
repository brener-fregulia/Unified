package unified.protocol.shulker;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Plans one Shulker Access operation without touching the game (shulker-access-v1.md §6). Platform-neutral: stacks
 * are opaque values of type {@code S} read and built only through {@link Items}, so the same rules run on the
 * integrated host, Unified Server Fabric and Paper, and in unit tests with a fake stack.
 *
 * <p>Rules every plan satisfies, checked again by {@link #conserves} before anything is written:
 * <ul>
 *   <li>Conservation: the same items, compared by item and full components, exist before and after.</li>
 *   <li>Stack limits: no slot exceeds its limit (an inner slot: the item's max stack size, at most 99).</li>
 *   <li>No nesting: nothing that {@link Items#mayEnterBox} refuses (a Shulker Box, vanilla's rule) enters the box.</li>
 *   <li>No no-op: an operation that would move nothing is refused ({@link ShulkerDetail#NOTHING} or
 *       {@link ShulkerDetail#FULL}), so every {@code OK} changed the state.</li>
 * </ul>
 */
public final class ShulkerPlanner<S> {
    /** How the planner reads and builds stacks. Implementations never mutate a stack they are given. */
    public interface Items<S> {
        S empty();

        boolean isEmpty(S stack);

        int count(S stack);

        /** The item's own max stack size. */
        int maxStackSize(S stack);

        /** Same item and same components (vanilla {@code isSameItemSameComponents}). */
        boolean same(S a, S b);

        /** A copy of {@code stack} with {@code count} items (empty for 0). */
        S withCount(S stack, int count);

        /** Whether {@code stack} may be stored inside a Shulker Box (vanilla {@code canFitInsideContainerItems}). */
        boolean mayEnterBox(S stack);
    }

    /** A parent slot that may receive items, with its own limit for a given stack (vanilla {@code Slot}). */
    public interface Destination<S> {
        int index();

        S stack();

        /** The slot's limit for {@code stack} ({@code Slot.getMaxStackSize(ItemStack)}). */
        int limit(S stack);

        /** Whether the slot accepts {@code stack} ({@code Slot.mayPlace}). */
        boolean accepts(S stack);
    }

    /** One changed parent slot. */
    public record ParentChange<S>(int index, S before, S after) {
    }

    /**
     * A planned result: the 27 inner stacks after, the cursor after, the parent slots that change, or a refusal
     * ({@code detail != 0}; then nothing else is meaningful).
     */
    public record Plan<S>(int detail, List<S> inner, S cursor, List<ParentChange<S>> parent) {
        public boolean ok() {
            return detail == ShulkerDetail.NONE;
        }
    }

    /** Largest stack an inner slot holds: a Shulker Box container's limit. */
    public static final int CONTAINER_LIMIT = 99;

    private final Items<S> items;

    public ShulkerPlanner(Items<S> items) {
        this.items = Objects.requireNonNull(items, "items");
    }

    private Plan<S> refuse(int detail) {
        return new Plan<>(detail, List.of(), items.empty(), List.of());
    }

    /** The limit of an inner slot for {@code stack}. */
    public int innerLimit(S stack) {
        return Math.min(items.maxStackSize(stack), CONTAINER_LIMIT);
    }

    /**
     * Plans EXTRACT, INSERT or SWAP, which touch only the box and the cursor.
     *
     * @param box the 27 inner stacks now
     * @param inner an inner slot, or {@link ShulkerAccessLimits#AUTO_SLOT} for INSERT
     */
    public Plan<S> cursorOp(ShulkerOp op, List<S> box, S cursor, int inner, ShulkerAmount amount) {
        requireBox(box);
        List<S> after = new ArrayList<>(box);
        boolean auto = inner == ShulkerAccessLimits.AUTO_SLOT;
        if (!auto && (inner < 0 || inner >= ShulkerAccessLimits.SLOTS)) {
            return refuse(ShulkerDetail.SLOT);
        }
        switch (op) {
            case EXTRACT -> {
                if (auto || amount == ShulkerAmount.ONE) {
                    return refuse(auto ? ShulkerDetail.SLOT : ShulkerDetail.OP);
                }
                S slot = box.get(inner);
                if (items.isEmpty(slot)) {
                    return refuse(ShulkerDetail.NOTHING);
                }
                int take;
                S newCursor;
                if (items.isEmpty(cursor)) {
                    take = amount == ShulkerAmount.HALF ? (items.count(slot) + 1) / 2 : items.count(slot);
                    take = Math.min(take, items.maxStackSize(slot));
                    newCursor = items.withCount(slot, take);
                } else {
                    if (amount != ShulkerAmount.ALL || !items.same(cursor, slot)) {
                        return refuse(ShulkerDetail.OP); // a different cursor stack is a SWAP
                    }
                    take = Math.min(items.count(slot), items.maxStackSize(cursor) - items.count(cursor));
                    if (take <= 0) {
                        return refuse(ShulkerDetail.FULL);
                    }
                    newCursor = items.withCount(cursor, items.count(cursor) + take);
                }
                after.set(inner, items.withCount(slot, items.count(slot) - take));
                return new Plan<>(ShulkerDetail.NONE, List.copyOf(after), newCursor, List.of());
            }
            case INSERT -> {
                if (items.isEmpty(cursor)) {
                    return refuse(ShulkerDetail.NOTHING);
                }
                if (!items.mayEnterBox(cursor)) {
                    return refuse(ShulkerDetail.NOT_ALLOWED);
                }
                if (amount == ShulkerAmount.HALF) {
                    return refuse(ShulkerDetail.OP);
                }
                int want = amount == ShulkerAmount.ONE ? 1 : items.count(cursor);
                int left;
                if (auto) {
                    left = fill(after, cursor, want, amount == ShulkerAmount.ONE);
                } else {
                    S slot = box.get(inner);
                    if (!items.isEmpty(slot) && !items.same(slot, cursor)) {
                        return refuse(ShulkerDetail.OP); // a different inner stack is a SWAP
                    }
                    int have = items.isEmpty(slot) ? 0 : items.count(slot);
                    int put = Math.min(want, innerLimit(cursor) - have);
                    if (put > 0) {
                        after.set(inner, items.withCount(cursor, have + put));
                    }
                    left = want - Math.max(put, 0);
                }
                int moved = want - left;
                if (moved <= 0) {
                    return refuse(ShulkerDetail.FULL);
                }
                return new Plan<>(ShulkerDetail.NONE, List.copyOf(after),
                        items.withCount(cursor, items.count(cursor) - moved), List.of());
            }
            case SWAP -> {
                if (auto) {
                    return refuse(ShulkerDetail.SLOT);
                }
                S slot = box.get(inner);
                if (items.isEmpty(cursor) || items.isEmpty(slot)) {
                    return refuse(ShulkerDetail.NOTHING);
                }
                if (items.same(cursor, slot)) {
                    return refuse(ShulkerDetail.OP); // the same kind merges with INSERT
                }
                if (!items.mayEnterBox(cursor)) {
                    return refuse(ShulkerDetail.NOT_ALLOWED);
                }
                if (items.count(cursor) > innerLimit(cursor) || items.count(slot) > items.maxStackSize(slot)) {
                    return refuse(ShulkerDetail.FULL);
                }
                after.set(inner, cursor);
                return new Plan<>(ShulkerDetail.NONE, List.copyOf(after), slot, List.of());
            }
            default -> {
                return refuse(ShulkerDetail.OP);
            }
        }
    }

    /**
     * QUICK_MOVE_OUT: the whole inner stack into {@code destinations} (the parent's player-inventory section in vanilla
     * quick-move order): first merging into equal stacks, then into empty slots. A partial move is allowed.
     */
    public Plan<S> quickMoveOut(List<S> box, S cursor, int inner, List<? extends Destination<S>> destinations) {
        requireBox(box);
        if (inner < 0 || inner >= ShulkerAccessLimits.SLOTS) {
            return refuse(ShulkerDetail.SLOT);
        }
        S slot = box.get(inner);
        if (items.isEmpty(slot)) {
            return refuse(ShulkerDetail.NOTHING);
        }
        int left = items.count(slot);
        List<ParentChange<S>> changes = new ArrayList<>();
        for (int pass = 0; pass < 2 && left > 0; pass++) {
            for (Destination<S> d : destinations) {
                if (left == 0) {
                    break;
                }
                S there = d.stack();
                boolean merge = pass == 0 && !items.isEmpty(there) && items.same(there, slot);
                boolean place = pass == 1 && items.isEmpty(there);
                if (!merge && !place || !d.accepts(slot)) {
                    continue;
                }
                int have = merge ? items.count(there) : 0;
                int room = Math.min(d.limit(slot), items.maxStackSize(slot)) - have;
                int put = Math.min(room, left);
                if (put > 0) {
                    changes.add(new ParentChange<>(d.index(), there, items.withCount(slot, have + put)));
                    left -= put;
                }
            }
        }
        if (left == items.count(slot)) {
            return refuse(ShulkerDetail.FULL);
        }
        List<S> after = new ArrayList<>(box);
        after.set(inner, items.withCount(slot, left));
        return new Plan<>(ShulkerDetail.NONE, List.copyOf(after), cursor, List.copyOf(changes));
    }

    /** QUICK_MOVE_IN: the parent slot's stack into the box, merging first, then into empty inner slots. */
    public Plan<S> quickMoveIn(List<S> box, S cursor, int parentIndex, S parent) {
        requireBox(box);
        if (items.isEmpty(parent)) {
            return refuse(ShulkerDetail.NOTHING);
        }
        if (!items.mayEnterBox(parent)) {
            return refuse(ShulkerDetail.NOT_ALLOWED);
        }
        List<S> after = new ArrayList<>(box);
        int left = fill(after, parent, items.count(parent), false);
        if (left == items.count(parent)) {
            return refuse(ShulkerDetail.FULL);
        }
        return new Plan<>(ShulkerDetail.NONE, List.copyOf(after), cursor,
                List.of(new ParentChange<>(parentIndex, parent, items.withCount(parent, left))));
    }

    /**
     * SA3.4 single-item transfer (Q-SA33-1): exactly one item between inner slot {@code inner} and the player slot
     * {@code player}, both named by the client and both validated here against the live stacks. Out: from the inner
     * slot into the player slot, which must be empty and accept the item, or hold the same item with room. In: from
     * the player slot into the inner slot, which must be empty or hold the same item with room; for
     * {@link ShulkerAccessLimits#AUTO_SLOT} the first equal stack with room, else the first empty slot. The cursor
     * never changes. Refusals: {@link ShulkerDetail#NOTHING} (an empty source), {@link ShulkerDetail#NOT_ALLOWED}
     * (an item a box refuses), {@link ShulkerDetail#SLOT} (a different item, or a slot that refuses it) and
     * {@link ShulkerDetail#FULL} (no room).
     */
    public Plan<S> transferOne(List<S> box, S cursor, int inner, boolean out, Destination<S> player) {
        requireBox(box);
        boolean auto = inner == ShulkerAccessLimits.AUTO_SLOT;
        if (player == null || (out || !auto) && (inner < 0 || inner >= ShulkerAccessLimits.SLOTS)) {
            return refuse(ShulkerDetail.SLOT);
        }
        List<S> after = new ArrayList<>(box);
        S there = player.stack();
        if (out) {
            S slot = box.get(inner);
            if (items.isEmpty(slot)) {
                return refuse(ShulkerDetail.NOTHING);
            }
            if (!player.accepts(slot) || !items.isEmpty(there) && !items.same(there, slot)) {
                return refuse(ShulkerDetail.SLOT);
            }
            int have = items.isEmpty(there) ? 0 : items.count(there);
            if (have + 1 > Math.min(player.limit(slot), items.maxStackSize(slot))) {
                return refuse(ShulkerDetail.FULL);
            }
            after.set(inner, items.withCount(slot, items.count(slot) - 1));
            return new Plan<>(ShulkerDetail.NONE, List.copyOf(after), cursor,
                    List.of(new ParentChange<>(player.index(), there, items.withCount(slot, have + 1))));
        }
        if (items.isEmpty(there)) {
            return refuse(ShulkerDetail.NOTHING);
        }
        if (!items.mayEnterBox(there)) {
            return refuse(ShulkerDetail.NOT_ALLOWED);
        }
        if (auto) {
            if (fill(after, there, 1, true) != 0) {
                return refuse(ShulkerDetail.FULL);
            }
        } else {
            S slot = box.get(inner);
            if (!items.isEmpty(slot) && !items.same(slot, there)) {
                return refuse(ShulkerDetail.SLOT);
            }
            int have = items.isEmpty(slot) ? 0 : items.count(slot);
            if (have + 1 > innerLimit(there)) {
                return refuse(ShulkerDetail.FULL);
            }
            after.set(inner, items.withCount(there, have + 1));
        }
        return new Plan<>(ShulkerDetail.NONE, List.copyOf(after), cursor,
                List.of(new ParentChange<>(player.index(), there, items.withCount(there, items.count(there) - 1))));
    }

    /**
     * SA3.5 {@link ShulkerOp#SWAP_PLAYER} (Q-SA34-2): vanilla's number-key and offhand-key swap between inner slot
     * {@code inner} and the player's hotbar or offhand slot {@code player}, as one exchange. Where vanilla would split
     * a stack that does not fit, or give back or drop the excess, this refuses instead: nothing is ever split,
     * dropped or placed elsewhere. The cursor never changes. Refusals: {@link ShulkerDetail#NOTHING} (both empty, or
     * the same stack on both sides), {@link ShulkerDetail#NOT_ALLOWED} (the player's stack may not enter a box),
     * {@link ShulkerDetail#SLOT} (the player slot refuses the inner stack) and {@link ShulkerDetail#FULL} (a stack
     * over the other side's limit).
     */
    public Plan<S> swapPlayer(List<S> box, S cursor, int inner, Destination<S> player) {
        requireBox(box);
        if (player == null || inner < 0 || inner >= ShulkerAccessLimits.SLOTS) {
            return refuse(ShulkerDetail.SLOT);
        }
        S slot = box.get(inner);
        S there = player.stack();
        boolean slotEmpty = items.isEmpty(slot);
        boolean thereEmpty = items.isEmpty(there);
        if (slotEmpty && thereEmpty
                || !slotEmpty && !thereEmpty && items.same(slot, there) && items.count(slot) == items.count(there)) {
            return refuse(ShulkerDetail.NOTHING);
        }
        if (!thereEmpty) {
            if (!items.mayEnterBox(there)) {
                return refuse(ShulkerDetail.NOT_ALLOWED);
            }
            if (items.count(there) > innerLimit(there)) {
                return refuse(ShulkerDetail.FULL);
            }
        }
        if (!slotEmpty) {
            if (!player.accepts(slot)) {
                return refuse(ShulkerDetail.SLOT);
            }
            if (items.count(slot) > Math.min(player.limit(slot), items.maxStackSize(slot))) {
                return refuse(ShulkerDetail.FULL);
            }
        }
        List<S> after = new ArrayList<>(box);
        after.set(inner, thereEmpty ? items.empty() : there);
        return new Plan<>(ShulkerDetail.NONE, List.copyOf(after), cursor,
                List.of(new ParentChange<>(player.index(), there, slotEmpty ? items.empty() : slot)));
    }

    /**
     * SA3.5 even split (Q-SA34-2): vanilla's left-drag distribution (quick craft type 0) of the cursor stack over the
     * inner slots {@code cells} and the player slots {@code players}, planned and applied as one operation. With
     * {@code k} destinations, each receives {@code count / k} more items, up to the smaller of the item's max stack
     * size and the slot's limit; what is left stays on the cursor. Stricter than vanilla, which skips a destination
     * that no longer qualifies: every destination must qualify, or nothing happens.
     *
     * <p>Requirements: {@code cells} distinct inner slots, {@code players} distinct slots, at least one inner slot and two or
     * more destinations in all, and at most as many destinations as the cursor holds items (vanilla adds a slot only while
     * the cursor has more items than slots). A destination qualifies when it is empty or holds the cursor's item and
     * components within its limit, accepts the item (a player slot's {@code mayPlace}; for the box, the nesting rule).
     * Refusals: {@link ShulkerDetail#NOTHING} (an empty cursor), {@link ShulkerDetail#OP} (too few or too many
     * destinations), {@link ShulkerDetail#NOT_ALLOWED} (an item a box refuses), {@link ShulkerDetail#SLOT} (a
     * destination that does not qualify) and {@link ShulkerDetail#FULL} (nothing would move).
     */
    public Plan<S> spread(List<S> box, S cursor, List<Integer> cells, List<? extends Destination<S>> players) {
        requireBox(box);
        if (items.isEmpty(cursor)) {
            return refuse(ShulkerDetail.NOTHING);
        }
        int k = cells.size() + players.size();
        if (cells.isEmpty() || k < 2 || k > items.count(cursor)) {
            return refuse(ShulkerDetail.OP);
        }
        if (!items.mayEnterBox(cursor)) {
            return refuse(ShulkerDetail.NOT_ALLOWED);
        }
        int per = items.count(cursor) / k;
        int max = items.maxStackSize(cursor);
        int moved = 0;
        List<S> after = new ArrayList<>(box);
        boolean[] seen = new boolean[ShulkerAccessLimits.SLOTS];
        for (int cell : cells) {
            if (cell < 0 || cell >= ShulkerAccessLimits.SLOTS || seen[cell]) {
                return refuse(ShulkerDetail.SLOT);
            }
            seen[cell] = true;
            S there = box.get(cell);
            int limit = innerLimit(cursor);
            int have = items.isEmpty(there) ? 0 : items.count(there);
            if (!items.isEmpty(there) && !items.same(there, cursor) || have > limit) {
                return refuse(ShulkerDetail.SLOT);
            }
            int place = Math.min(per + have, limit);
            after.set(cell, place == 0 ? items.empty() : items.withCount(cursor, place));
            moved += place - have;
        }
        List<ParentChange<S>> changes = new ArrayList<>();
        java.util.Set<Integer> indices = new java.util.HashSet<>();
        for (Destination<S> d : players) {
            if (d == null || !indices.add(d.index())) {
                return refuse(ShulkerDetail.SLOT);
            }
            S there = d.stack();
            int limit = Math.min(max, d.limit(cursor));
            int have = items.isEmpty(there) ? 0 : items.count(there);
            if (!d.accepts(cursor) || !items.isEmpty(there) && !items.same(there, cursor) || have > limit) {
                return refuse(ShulkerDetail.SLOT);
            }
            int place = Math.min(per + have, limit);
            if (place != have) {
                changes.add(new ParentChange<>(d.index(), there, items.withCount(cursor, place)));
                moved += place - have;
            }
        }
        if (moved <= 0) {
            return refuse(ShulkerDetail.FULL);
        }
        return new Plan<>(ShulkerDetail.NONE, List.copyOf(after),
                items.withCount(cursor, items.count(cursor) - moved), List.copyOf(changes));
    }

    /** Merges {@code want} of {@code stack} into equal inner stacks, then empty ones; returns what is left. */
    private int fill(List<S> box, S stack, int want, boolean single) {
        int left = want;
        for (int pass = 0; pass < 2 && left > 0; pass++) {
            for (int i = 0; i < box.size() && left > 0; i++) {
                S there = box.get(i);
                boolean merge = pass == 0 && !items.isEmpty(there) && items.same(there, stack);
                boolean place = pass == 1 && items.isEmpty(there);
                if (!merge && !place) {
                    continue;
                }
                int have = merge ? items.count(there) : 0;
                int put = Math.min(innerLimit(stack) - have, left);
                if (put > 0) {
                    box.set(i, items.withCount(stack, have + put));
                    left -= put;
                    if (single) {
                        return left;
                    }
                }
            }
        }
        return left;
    }

    private static void requireBox(List<?> box) {
        if (box == null || box.size() != ShulkerAccessLimits.SLOTS) {
            throw new IllegalArgumentException("a Shulker Box has " + ShulkerAccessLimits.SLOTS + " slots");
        }
    }

    /**
     * Whether {@code before} and {@code after} hold the same items, by item and full components (order and slot
     * do not matter). Every engine checks a plan with this before writing.
     */
    public boolean conserves(List<S> before, List<S> after) {
        List<S> kinds = new ArrayList<>();
        List<long[]> totals = new ArrayList<>();
        add(before, kinds, totals, 1);
        add(after, kinds, totals, -1);
        for (long[] t : totals) {
            if (t[0] != 0) {
                return false;
            }
        }
        return true;
    }

    private void add(List<S> stacks, List<S> kinds, List<long[]> totals, int sign) {
        for (S s : stacks) {
            if (s == null || items.isEmpty(s)) {
                continue;
            }
            int k = 0;
            while (k < kinds.size() && !items.same(kinds.get(k), s)) {
                k++;
            }
            if (k == kinds.size()) {
                kinds.add(s);
                totals.add(new long[1]);
            }
            totals.get(k)[0] += (long) sign * items.count(s);
        }
    }

    /** Whether every stack respects its limit: inner stacks the container limit, the cursor its max stack size. */
    public boolean withinLimits(Plan<S> plan) {
        for (S s : plan.inner()) {
            if (!items.isEmpty(s) && (items.count(s) > innerLimit(s) || !items.mayEnterBox(s))) {
                return false;
            }
        }
        return items.isEmpty(plan.cursor()) || items.count(plan.cursor()) <= items.maxStackSize(plan.cursor());
    }
}
