package unified.qol.feature.inventorysearch;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Walks the items inside a visible container item (US2.2, inventory-search-v1.md §16): depth 1 is an item directly
 * inside it, depth 2 an item inside a container inside it, and so on. Depth-first in slot order, without recursion,
 * so deep data cannot overflow the stack. Minecraft-free: {@code children} lists a value's direct contents (empty for
 * anything that is not a supported container).
 *
 * <p>Limits, from the vanilla 26.3 data structures (shulker boxes and other items that cannot go inside containers
 * never nest in survival; bundles weigh 1/16 each plus their contents and hold a total weight of 1):
 * <ul>
 *   <li>{@link #MAX_DEPTH} 17: the deepest survival chain is a shulker box holding a bundle with 15 bundles nested
 *       inside it, whose innermost item is at depth 17.</li>
 *   <li>{@link #MAX_ENTRIES} 2048 per visible slot: a full survival shulker box is at most 27 bundles of at most 64
 *       entries each (each entry weighs at least 1/64 of its outermost bundle), 27 + 27 × 64 = 1755.</li>
 * </ul>
 * Deeper or larger data (made with commands) is walked up to the limits and the rest ignored. A container whose
 * contents cannot be read contributes no guessed children and qualifies the total.
 */
final class NestedContents {
    static final int MAX_DEPTH = 17;
    static final int MAX_ENTRIES = 2048;

    /** An item found inside the container, at {@code depth} (1 or more). */
    record Found<S>(int depth, S item) {
    }

    /** What a walk found and whether a limit or unreadable data cut it short. */
    record Walk<S>(List<Found<S>> found, boolean limited, boolean malformed, boolean unknown) {
        boolean partial() {
            return limited || malformed || unknown;
        }
    }

    private static final class Status {
        boolean malformed;
        boolean unknown;
    }

    private NestedContents() {
    }

    static <S> Walk<S> walk(S root, Function<S, List<S>> children) {
        return walk(root, children, MAX_DEPTH, MAX_ENTRIES);
    }

    static <S> Walk<S> walk(S root, Function<S, List<S>> children, int maxDepth, int maxEntries) {
        return walk(root, children, maxDepth, maxEntries, value -> false);
    }

    static <S> Walk<S> walk(S root, Function<S, List<S>> children, int maxDepth, int maxEntries,
            Predicate<S> unknown) {
        Status status = new Status();
        Iterator<S> top = read(root, children, unknown, status);
        if (!top.hasNext()) {
            return new Walk<>(List.of(), false, status.malformed, status.unknown);
        }
        List<Found<S>> found = new ArrayList<>();
        boolean limited = false;
        Deque<Iterator<S>> path = new ArrayDeque<>(); // path.size() is the depth of the next item
        path.push(top);
        while (!path.isEmpty()) {
            Iterator<S> level = path.peek();
            if (!level.hasNext()) {
                path.pop();
                continue;
            }
            if (found.size() >= maxEntries) {
                limited = true;
                break;
            }
            S item = level.next();
            int depth = path.size();
            found.add(new Found<>(depth, item));
            Iterator<S> inner = read(item, children, unknown, status);
            if (inner.hasNext()) {
                if (depth >= maxDepth) {
                    limited = true; // its contents would be deeper than the limit
                } else {
                    path.push(inner);
                }
            }
        }
        return new Walk<>(List.copyOf(found), limited, status.malformed, status.unknown);
    }

    private static <S> Iterator<S> read(S value, Function<S, List<S>> children,
            Predicate<S> unknown, Status status) {
        try {
            status.unknown |= unknown.test(value);
            return List.copyOf(children.apply(value)).iterator();
        } catch (RuntimeException e) {
            status.malformed = true;
            return List.<S>of().iterator();
        }
    }
}
