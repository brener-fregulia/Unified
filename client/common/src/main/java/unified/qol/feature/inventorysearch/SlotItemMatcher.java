package unified.qol.feature.inventorysearch;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.LongSupplier;
import org.jspecify.annotations.Nullable;
import unified.qol.search.item.ItemQuerySyntax;
import unified.qol.search.match.ItemMatcher;
import unified.qol.search.match.SearchEntry;
import unified.qol.search.match.SearchGeneration;
import unified.qol.search.match.SearchMatch;
import unified.qol.search.match.SearchResult;
import unified.qol.search.match.SearchSnapshot;

/**
 * Which slots match an {@link InventoryQuery} (inventory-search-v1.md §4, revised by US2.1 with Q-USR7 and by US2.2
 * for container contents). The candidates are every visible slot's own item (depth 0) and, when prepared, the items
 * inside it ({@link SlotItem#contents}, depth 1 or more); a slot is marked at the smallest matching depth.
 * <ul>
 *   <li>Tag ({@code #…}): a candidate whose item has a matching tag ({@link ItemQuerySyntax#matchesId}). Strict.</li>
 *   <li>Identifier ({@code …:…}): a candidate whose item's registry id matches. Strict.</li>
 *   <li>Plain text: the union of V1's rule (every word inside a name, the id or an enchantment; the "host" result,
 *       like a vanilla search) and Unified Search's strong matches (active-language and English names, aliases,
 *       accents, any word order); only when both find nothing among all candidates, direct and nested, Unified
 *       Search's fuzzy fallback ({@link ItemMatcher}, the creative inventory's rule). So a strong match anywhere,
 *       inside a container or not, suppresses fuzzy matches everywhere.</li>
 * </ul>
 * Slots are only marked: nothing is reordered or moved. The Unified snapshot has one entry per distinct item
 * ({@code key}: same item, same components), built on the first plain-text query after the slots or the shared
 * generation changed, and reused while typing; entries of items still present are kept across rebuilds.
 *
 * <p>Minecraft-free: {@code entry} builds a Unified entry from a stack. Render thread only.
 *
 * @param <S> the stack type
 */
public final class SlotItemMatcher<S> implements SlotSearchIndex.Matcher<SlotItem<S>, InventoryQuery> {
    /** Where a candidate is: its visible slot and its DFS ordinal (-1 for the root). */
    private record Place(int slot, int ordinal) {
    }

    /** One distinct item and every place it occurs. */
    private record Candidate<S>(S stack, List<Place> places) {
    }

    private final BiFunction<Object, S, SearchEntry<Object>> entry;
    private final Function<S, Object> key;
    private final LongSupplier generation;
    private @Nullable SearchSnapshot<Object> snapshot;
    private Map<Object, Candidate<S>> candidates = Map.of();
    private Map<Object, SearchEntry<Object>> entries = new HashMap<>();
    private int snapshotVersion = -1;
    private long snapshotGeneration = -1;
    private long snapshotsBuilt;
    private long entriesBuilt;

    /**
     * @param entry the Unified entry of a stack (the host is its {@code key})
     * @param key a value equal for stacks of the same item with the same components
     * @param generation the shared item search generation (language data)
     */
    public SlotItemMatcher(BiFunction<Object, S, SearchEntry<Object>> entry, Function<S, Object> key,
            LongSupplier generation) {
        this.entry = entry;
        this.key = key;
        this.generation = generation;
    }

    @FunctionalInterface
    private interface Visitor<S> {
        void visit(int slot, int ordinal, SlotItem<S> item);
    }

    private static <S> void forEach(List<@Nullable SlotItem<S>> slots, Visitor<S> visitor) {
        for (int i = 0; i < slots.size(); i++) {
            SlotItem<S> slot = slots.get(i);
            if (slot == null) {
                continue;
            }
            visitor.visit(i, -1, slot);
            for (int n = 0; n < slot.contents().size(); n++) {
                visitor.visit(i, n, slot.contents().get(n).item());
            }
        }
    }

    @Override
    public SlotMarks match(List<@Nullable SlotItem<S>> slots, int version, InventoryQuery query) {
        SlotMarks out = SlotMarks.forItems(slots);
        ItemQuerySyntax syntax = query.syntax();
        switch (syntax.kind()) {
            case EMPTY -> {
            }
            case TAG -> forEach(slots, (i, ordinal, item) -> {
                if (hasTag(item, syntax)) {
                    out.occurrence(i, ordinal, slots.get(i));
                }
            });
            case IDENTIFIER -> forEach(slots, (i, ordinal, item) -> {
                if (syntax.matchesId(item.namespace(), item.path())) {
                    out.occurrence(i, ordinal, slots.get(i));
                }
            });
            case PLAIN -> plain(slots, version, query, out);
        }
        return out;
    }

    private static boolean hasTag(SlotItem<?> slot, ItemQuerySyntax syntax) {
        for (SlotItem.TagId tag : slot.tags()) {
            if (syntax.matchesId(tag.namespace(), tag.path())) {
                return true;
            }
        }
        return false;
    }

    private void plain(List<@Nullable SlotItem<S>> slots, int version, InventoryQuery query, SlotMarks out) {
        wordsOnly(slots, query, out);
        SearchSnapshot<Object> s = snapshot(slots, version);
        SearchResult<Object> unified = ItemMatcher.search(s, query.item(), out.any());
        for (SearchMatch<Object> match : unified.matches()) {
            Candidate<S> candidate = candidates.get(match.entry().host());
            if (candidate != null) {
                for (Place place : candidate.places()) {
                    out.occurrence(place.slot(), place.ordinal(), slots.get(place.slot()));
                }
            }
        }
    }

    static <S> SlotMarks wordsOnly(List<@Nullable SlotItem<S>> slots, InventoryQuery query, SlotMarks out) {
        if (query.syntax().kind() == ItemQuerySyntax.Kind.PLAIN) {
            forEach(slots, (i, ordinal, item) -> {
                if (query.words().matchesAll(item.words())) out.occurrence(i, ordinal, slots.get(i));
            });
        }
        return out;
    }

    private SearchSnapshot<Object> snapshot(List<@Nullable SlotItem<S>> slots, int version) {
        long current = generation.getAsLong();
        SearchSnapshot<Object> s = snapshot;
        if (s != null && snapshotVersion == version && snapshotGeneration == current) {
            return s;
        }
        Map<Object, Candidate<S>> found = new LinkedHashMap<>();
        forEach(slots, (i, ordinal, item) -> found.computeIfAbsent(key.apply(item.stack()),
                k -> new Candidate<>(item.stack(), new ArrayList<>())).places().add(new Place(i, ordinal)));
        Map<Object, SearchEntry<Object>> kept = current == snapshotGeneration ? entries : Map.of();
        Map<Object, SearchEntry<Object>> next = new HashMap<>();
        List<SearchEntry<Object>> list = new ArrayList<>(found.size());
        for (Map.Entry<Object, Candidate<S>> e : found.entrySet()) {
            SearchEntry<Object> built = kept.get(e.getKey());
            if (built == null) {
                built = entry.apply(e.getKey(), e.getValue().stack());
                entriesBuilt++;
            }
            next.put(e.getKey(), built);
            list.add(built);
        }
        s = SearchSnapshot.of(list, new SearchGeneration(current, version));
        snapshot = s;
        candidates = found;
        entries = next;
        snapshotVersion = version;
        snapshotGeneration = current;
        snapshotsBuilt++;
        return s;
    }

    /** How many slot snapshots were built (tests: typing reuses one). */
    public long snapshotsBuilt() {
        return snapshotsBuilt;
    }

    /** How many Unified entries were built (tests: repeated and unchanged items reuse theirs). */
    public long entriesBuilt() {
        return entriesBuilt;
    }
}
