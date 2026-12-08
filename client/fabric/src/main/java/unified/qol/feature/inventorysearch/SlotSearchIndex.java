package unified.qol.feature.inventorysearch;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;
import unified.qol.search.SearchQuery;
import unified.qol.search.SearchableText;

/**
 * The prepared search text of one open screen's slots (inventory-search-v1.md §6). Owned by that screen's
 * {@link InventorySearchSession}; there is no global cache.
 *
 * <p>{@link #refresh} runs at most once per client tick (and when the screen opens). A slot is prepared again only
 * when its entry is no longer {@code same} as the stored snapshot (another item or other components; a count change
 * is not a change), or when the {@code context} changes (the game language, compared with {@code equals}): then every
 * slot is prepared again. Nothing is prepared per frame. {@link #matches} is cached until the query or the index
 * changes, so drawing only reads a {@link SlotMatches}.
 *
 * <p>Free of Minecraft types: {@code T} is an item stack in game and a plain value in unit tests. Render thread only.
 *
 * @param <T> a slot's value (non-null; an empty slot is a null entry)
 */
public final class SlotSearchIndex<T> {
    private final BiPredicate<T, T> same;
    private final UnaryOperator<T> snapshot;
    private final Function<T, SearchableText> prepare;
    private @Nullable Object context;
    private final List<@Nullable T> stored = new ArrayList<>();
    private final List<@Nullable SearchableText> texts = new ArrayList<>();
    private @Nullable SlotMatches lastMatches;
    private int version;
    private long preparedCount;

    /**
     * @param same whether a stored snapshot ({@code stored}) still describes the current value ({@code current})
     * @param snapshot the value kept for later {@code same} checks
     * @param prepare the searchable text of a value
     */
    public SlotSearchIndex(BiPredicate<T, T> same, UnaryOperator<T> snapshot, Function<T, SearchableText> prepare) {
        this.same = same;
        this.snapshot = snapshot;
        this.prepare = prepare;
    }

    /** Incremented whenever a slot's prepared text changes, appears or disappears. */
    public int getVersion() {
        return version;
    }

    /** How many slots have been prepared so far (for tests and measurements). */
    public long getPreparedCount() {
        return preparedCount;
    }

    /** The number of slots currently indexed. */
    public int size() {
        return texts.size();
    }

    /**
     * Brings the index up to date with {@code size} slots; {@code entry} gives slot {@code i}'s current value, or null
     * when it is empty. Returns whether anything changed.
     */
    public boolean refresh(int size, Object context, IntFunction<? extends @Nullable T> entry) {
        boolean changed = false;
        if (!Objects.equals(context, this.context)) {
            this.context = context;
            stored.clear();
            texts.clear();
            changed = true;
        }
        while (texts.size() > size) {
            stored.removeLast();
            texts.removeLast();
            changed = true;
        }
        for (int i = 0; i < size; i++) {
            T current = entry.apply(i);
            if (i >= texts.size()) {
                stored.add(null);
                texts.add(null);
            }
            T old = stored.get(i);
            if (current == null) {
                if (old != null || texts.get(i) != null) {
                    stored.set(i, null);
                    texts.set(i, null);
                    changed = true;
                }
            } else if (old == null || !same.test(old, current)) {
                stored.set(i, snapshot.apply(current));
                texts.set(i, prepare.apply(current));
                preparedCount++;
                changed = true;
            }
        }
        if (changed) {
            version++;
        }
        return changed;
    }

    /** The prepared text of slot {@code index}, or null when it is empty or not indexed. */
    public @Nullable SearchableText text(int index) {
        return index >= 0 && index < texts.size() ? texts.get(index) : null;
    }

    /** The slots matching {@code query}; recomputed only when the query or the index changed. */
    public SlotMatches matches(SearchQuery query) {
        SlotMatches last = lastMatches;
        if (last != null && last.version == version && last.query().equals(query)) {
            return last;
        }
        BitSet occupied = new BitSet(texts.size());
        BitSet matched = new BitSet(texts.size());
        for (int i = 0; i < texts.size(); i++) {
            SearchableText text = texts.get(i);
            if (text == null) {
                continue;
            }
            occupied.set(i);
            if (!query.isEmpty() && query.matchesAll(text)) {
                matched.set(i);
            }
        }
        SlotMatches result = new SlotMatches(query, version, occupied, matched);
        lastMatches = result;
        return result;
    }
}
