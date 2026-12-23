package unified.qol.feature.enhancedstats;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * Which rows the Items tab gets (enhanced-statistics-v1.md §2.6 G5, Q-ES3), free of Minecraft types.
 *
 * <p>Vanilla lists items with an item counter above 0, plus {@code block.asItem()} for every mined block, and reads a
 * row's mined count from the item's own block. So a mined block whose item places another block (a wall torch: its
 * item is the torch, which places the standing torch) or that has no item (air) is never shown, and a row may appear
 * for an item whose own block was never mined. Here:
 * <ul>
 * <li>item rows: items with an item counter above 0, and items whose own block (the one they place) was mined;
 * <li>block-only rows: mined blocks that no item row shows, in their recorded order.
 * </ul>
 */
public final class ItemRowRules {
    /** The Items tab's rows: item rows in order, then the block-only rows. Both lists are immutable. */
    public record Plan<I, B>(List<I> items, List<B> blocksOnly) {
        public Plan {
            items = List.copyOf(items);
            blocksOnly = List.copyOf(blocksOnly);
        }
    }

    private ItemRowRules() {
    }

    /**
     * @param itemOf the block's item, or null when it has none ({@code asItem()} is air)
     * @param blockOf the block an item places, or null when it is not a block item
     */
    public static <I, B> Plan<I, B> plan(Collection<I> itemsWithCounters, Map<B, Integer> mined,
            Function<B, @Nullable I> itemOf, Function<I, @Nullable B> blockOf) {
        Set<I> items = new LinkedHashSet<>(itemsWithCounters);
        for (Map.Entry<B, Integer> e : mined.entrySet()) {
            I item = itemOf.apply(e.getKey());
            if (item != null && e.getValue() > 0 && Objects.equals(blockOf.apply(item), e.getKey())) {
                items.add(item);
            }
        }
        Set<B> shown = new HashSet<>();
        for (I item : items) {
            B block = blockOf.apply(item);
            if (block != null) {
                shown.add(block);
            }
        }
        List<B> blocksOnly = new ArrayList<>();
        for (Map.Entry<B, Integer> e : mined.entrySet()) {
            if (e.getValue() > 0 && !shown.contains(e.getKey())) {
                blocksOnly.add(e.getKey());
            }
        }
        return new Plan<>(new ArrayList<>(items), blocksOnly);
    }
}
