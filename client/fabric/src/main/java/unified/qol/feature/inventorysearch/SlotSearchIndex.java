package unified.qol.feature.inventorysearch;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;

/**
 * The prepared search data of one open screen's slots (inventory-search-v1.md §6). Owned by that screen's
 * {@link InventorySearchSession}; there is no global cache.
 *
 * <p>{@link #refresh} runs at most once per client tick (and when the screen opens). A slot is prepared again only
 * when its entry is no longer {@code same} as the stored snapshot (another item or other components; a count change
 * is not a change), or when the {@code context} changes (the game language and the shared item search generation,
 * compared with {@code equals}): then every slot is prepared again. Nothing is prepared per frame. {@link #matches}
 * is cached until the query or the index changes, so drawing only reads a {@link SlotMatches}.
 *
 * <p>Free of Minecraft types: {@code T} is an item stack in game and a plain value in unit tests. Render thread only.
 *
 * @param <T> a slot's value (non-null; an empty slot is a null entry)
 * @param <P> a slot's prepared search data
 */
public final class SlotSearchIndex<T, P> {
    /** Which prepared slots match a query, and at which depth; {@code slots} has nulls for empty slots. */
    @FunctionalInterface
    public interface Matcher<P, Q> {
        SlotMarks match(List<@Nullable P> slots, int version, Q query);
    }

    private final BiPredicate<T, T> same;
    private final UnaryOperator<T> snapshot;
    private final Function<T, P> prepare;
    private final ToIntFunction<T> quantity;
    private int[] quantities = new int[0];
    private boolean quantitiesChanged;
    private @Nullable Object context;
    private final List<@Nullable T> stored = new ArrayList<>();
    private final List<@Nullable P> texts = new ArrayList<>();
    private @Nullable SlotMatches lastMatches;
    private int version;
    private long preparedCount;

    /**
     * @param same whether a stored snapshot ({@code stored}) still describes the current value ({@code current})
     * @param snapshot the value kept for later {@code same} checks
     * @param prepare the prepared search data of a value
     */
    public SlotSearchIndex(BiPredicate<T, T> same, UnaryOperator<T> snapshot, Function<T, P> prepare) {
        this(same, snapshot, prepare, value -> 1);
    }

    public SlotSearchIndex(BiPredicate<T, T> same, UnaryOperator<T> snapshot, Function<T, P> prepare,
            ToIntFunction<T> quantity) {
        this.quantity = quantity;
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
     * when it is empty. Returns whether metadata changed. Count-only changes invalidate just the totals.
     */
    public boolean refresh(int size, Object context, IntFunction<? extends @Nullable T> entry) {
        boolean changed = false;
        if (quantities.length != size) quantities = java.util.Arrays.copyOf(quantities, size);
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
            int units = current == null ? 0 : quantity.applyAsInt(current);
            if (quantities[i] != units) {
                quantities[i] = units;
                quantitiesChanged = true;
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

    /** The prepared data of slot {@code index}, or null when it is empty or not indexed. */
    public @Nullable P text(int index) {
        return index >= 0 && index < texts.size() ? texts.get(index) : null;
    }

    /**
     * The slots matching {@code query} (empty: nothing marked); recomputed only when the query or the index changed.
     * {@code matcher} sees only the prepared data and never empty slots.
     */
    public <Q> SlotMatches matches(Q query, boolean empty, Matcher<P, Q> matcher) {
        SlotMatches last = lastMatches;
        if (last != null && last.version == version && last.query().equals(query)) {
            if (!quantitiesChanged) return last;
            quantitiesChanged = false;
            return lastMatches = last.recount(quantities);
        }
        BitSet occupied = new BitSet(texts.size());
        for (int i = 0; i < texts.size(); i++) {
            if (texts.get(i) != null) {
                occupied.set(i);
            }
        }
        SlotMarks marks = empty ? new SlotMarks(texts.size()) : matcher.match(texts, version, query);
        SlotMatches result = new SlotMatches(query, !empty, version, occupied, marks, quantities);
        quantitiesChanged = false;
        lastMatches = result;
        return result;
    }
}
