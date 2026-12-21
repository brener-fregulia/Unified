package unified.qol.feature.enhanceddebug;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Ordering of per-type counts (enhanced-debug-v1.md §7.3); independent of Minecraft so it is unit-tested. */
final class MobCounts {
    /** One entity type in the block: its key, localized name and count. */
    record Group<K>(K key, String name, int count) {
    }

    private MobCounts() {
    }

    /**
     * Largest group first; equal counts by localized name, then by the key's text, so the order never depends on
     * iteration order.
     */
    static <K> List<Group<K>> order(Map<K, Integer> counts, Function<K, String> name, Function<K, String> keyText) {
        List<Group<K>> groups = new ArrayList<>(counts.size());
        for (var e : counts.entrySet()) {
            groups.add(new Group<>(e.getKey(), name.apply(e.getKey()), e.getValue()));
        }
        groups.sort(Comparator.<Group<K>>comparingInt(g -> -g.count())
                .thenComparing(Group::name)
                .thenComparing(g -> keyText.apply(g.key())));
        return List.copyOf(groups);
    }

    static <K> int total(List<Group<K>> groups) {
        int total = 0;
        for (Group<K> g : groups) {
            total += g.count();
        }
        return total;
    }

    /** The count of {@code key}'s group, 0 when absent. */
    static <K> int countOf(List<Group<K>> groups, K key) {
        for (Group<K> g : groups) {
            if (g.key().equals(key)) {
                return g.count();
            }
        }
        return 0;
    }
}
