package unified.qol.feature.inventorysort;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiPredicate;

/** Each identity number denotes an exact component variant, assigned in encounter order. */
final class SortPlanner {
    record Stack(String id, int category, int identity, int count, int limit) {
        Stack {
            if (id.isBlank() || count < 1 || count > limit || limit > 99 || identity < 0) {
                throw new IllegalArgumentException("invalid stack");
            }
        }

        Stack with(int size) {
            return size == 0 ? null : new Stack(id, category, identity, size, limit);
        }
    }

    // null denotes an empty slot or cursor.
    record Click(int slot, Stack after, Stack cursor) {}

    private final List<Stack> slots;
    private final List<Click> clicks = new ArrayList<>();
    private final BiPredicate<Integer, Stack> accepts;
    private Stack cursor;

    private SortPlanner(List<Stack> input, BiPredicate<Integer, Stack> accepts) {
        slots = new ArrayList<>(input);
        this.accepts = accepts;
    }

    static List<Click> plan(List<Stack> input, boolean[] locked, boolean merge, boolean category,
            BiPredicate<Integer, Stack> accepts) {
        int n = input.size();
        if (n > 54 || n != locked.length) throw new IllegalArgumentException("invalid layout");
        var p = new SortPlanner(input, accepts);
        var slots = p.slots;
        for (int i = 0; i < n; i++) {
            Stack a = slots.get(i);
            if (locked[i] || a == null) continue;
            if (!accepts.test(i, a)) throw new IllegalArgumentException("invalid source");
            for (int j = i + 1; j < n; j++) {
                Stack b = slots.get(j);
                if (locked[j] || b == null || a.identity != b.identity) continue;
                if (!a.with(1).equals(b.with(1))) throw new IllegalArgumentException("inconsistent identity");
                if (merge && a.count < a.limit) {
                    p.exchange(j, i);
                    a = slots.get(i);
                }
            }
        }
        Comparator<Stack> order = Comparator.comparingInt((Stack s) -> category ? s.category : 0)
                .thenComparing(Stack::id).thenComparingInt(Stack::identity);
        order = Comparator.nullsLast(order);
        for (int i = 0; i < n; i++) {
            if (locked[i]) continue;
            int best = i;
            for (int j = i + 1; j < n; j++) {
                if (!locked[j] && order.compare(slots.get(j), slots.get(best)) < 0) best = j;
            }
            if (best != i) p.exchange(best, i);
        }
        if (p.clicks.size() > 318) throw new IllegalArgumentException("click budget");
        return List.copyOf(p.clicks);
    }

    private void exchange(int from, int to) {
        pickup(from);
        pickup(to);
        if (cursor != null) pickup(from);
        if (cursor != null) throw new IllegalArgumentException("no workspace");
    }

    private void pickup(int i) {
        Stack old = slots.get(i);
        Stack next = cursor;
        if (cursor != null && old != null && cursor.identity == old.identity) {
            int moved = Math.min(cursor.count, old.limit - old.count);
            next = old.with(old.count + moved);
            cursor = cursor.with(cursor.count - moved);
        } else {
            cursor = old;
        }
        if (next != null && !accepts.test(i, next)) throw new IllegalArgumentException("unsafe placement");
        slots.set(i, next);
        clicks.add(new Click(i, next, cursor));
    }
}
