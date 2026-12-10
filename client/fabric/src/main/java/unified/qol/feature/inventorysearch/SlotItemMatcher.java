package unified.qol.feature.inventorysearch;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.function.BiFunction;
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
 * Which slots match an {@link InventoryQuery} (inventory-search-v1.md §4, revised by US2.1 with Q-USR7):
 * <ul>
 *   <li>Tag ({@code #…}): a slot whose item has a matching tag ({@link ItemQuerySyntax#matchesId}). Strict.</li>
 *   <li>Identifier ({@code …:…}): a slot whose item's registry id matches. Strict.</li>
 *   <li>Plain text: the union of V1's rule (every word inside a name, the id or an enchantment; the "host" result,
 *       like a vanilla search) and Unified Search's strong matches (active-language and English names, aliases,
 *       accents, any word order); only when both find nothing in the screen's slots, Unified Search's fuzzy
 *       fallback ({@link ItemMatcher}, the creative inventory's rule).</li>
 * </ul>
 * Slots are only marked: nothing is reordered or moved. The Unified snapshot of the screen's slots is built on the
 * first plain-text query after the slots or the shared generation changed, and reused while typing.
 *
 * <p>Minecraft-free: {@code entry} builds a slot's Unified entry from its stack. Render thread only.
 *
 * @param <S> the stack type
 */
public final class SlotItemMatcher<S> implements SlotSearchIndex.Matcher<SlotItem<S>, InventoryQuery> {
    private final BiFunction<Integer, S, SearchEntry<Integer>> entry;
    private final LongSupplier generation;
    private @Nullable SearchSnapshot<Integer> snapshot;
    private int snapshotVersion = -1;
    private long snapshotGeneration = -1;
    private long snapshotsBuilt;

    /**
     * @param entry the Unified entry of the stack in slot {@code index} (the slot index is the entry's host)
     * @param generation the shared item search generation (language data)
     */
    public SlotItemMatcher(BiFunction<Integer, S, SearchEntry<Integer>> entry, LongSupplier generation) {
        this.entry = entry;
        this.generation = generation;
    }

    @Override
    public BitSet match(List<@Nullable SlotItem<S>> slots, int version, InventoryQuery query) {
        BitSet out = new BitSet(slots.size());
        ItemQuerySyntax syntax = query.syntax();
        switch (syntax.kind()) {
            case EMPTY -> {
            }
            case TAG -> {
                for (int i = 0; i < slots.size(); i++) {
                    SlotItem<S> slot = slots.get(i);
                    if (slot != null && hasTag(slot, syntax)) {
                        out.set(i);
                    }
                }
            }
            case IDENTIFIER -> {
                for (int i = 0; i < slots.size(); i++) {
                    SlotItem<S> slot = slots.get(i);
                    if (slot != null && syntax.matchesId(slot.namespace(), slot.path())) {
                        out.set(i);
                    }
                }
            }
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

    private void plain(List<@Nullable SlotItem<S>> slots, int version, InventoryQuery query, BitSet out) {
        for (int i = 0; i < slots.size(); i++) {
            SlotItem<S> slot = slots.get(i);
            if (slot != null && query.words().matchesAll(slot.words())) {
                out.set(i);
            }
        }
        SearchResult<Integer> unified = ItemMatcher.search(snapshot(slots, version), query.item(), !out.isEmpty());
        for (SearchMatch<Integer> match : unified.matches()) {
            out.set(match.entry().host());
        }
    }

    private SearchSnapshot<Integer> snapshot(List<@Nullable SlotItem<S>> slots, int version) {
        long current = generation.getAsLong();
        SearchSnapshot<Integer> s = snapshot;
        if (s != null && snapshotVersion == version && snapshotGeneration == current) {
            return s;
        }
        List<SearchEntry<Integer>> entries = new ArrayList<>();
        for (int i = 0; i < slots.size(); i++) {
            SlotItem<S> slot = slots.get(i);
            if (slot != null) {
                entries.add(entry.apply(i, slot.stack()));
            }
        }
        s = SearchSnapshot.of(entries, new SearchGeneration(current, version));
        snapshot = s;
        snapshotVersion = version;
        snapshotGeneration = current;
        snapshotsBuilt++;
        return s;
    }

    /** How many slot snapshots were built (tests: typing reuses one). */
    public long snapshotsBuilt() {
        return snapshotsBuilt;
    }
}
