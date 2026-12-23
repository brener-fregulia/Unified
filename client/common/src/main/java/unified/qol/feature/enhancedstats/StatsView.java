package unified.qol.feature.enhancedstats;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import org.jspecify.annotations.Nullable;
import unified.qol.search.SearchQuery;

/**
 * Search, filters and sorting over prepared rows (enhanced-statistics-v1.md §4). Pure: the same inputs always give the
 * same list, independent of drawing; nothing is formatted or folded here.
 * <ul>
 * <li>Search: {@link StatsSearch} over the rows the filters allow (the shared core's AND of words over each row's
 * prepared name and id, plus Unified Search's matching while that feature is on; it never reorders).
 * <li>Sorting is total and stable: the chosen key in the chosen direction, then the folded name ascending, then the
 * id ascending, whatever the direction, so equal values never swap between two sorts. A "not applicable" value (-1,
 * Items tab) always sorts last.
 * <li>Units are never compared across groups: General sorts inside each unit section.
 * <li>Hide zeros is explicit: General drops rows whose value is 0; Items and Mobs, sorted by a counter, drop rows whose
 * counter is 0 or not applicable (sorted by name, rows are only the ones vanilla lists: some counter above 0).
 * </ul>
 * The lists are rebuilt when the data, search or view changes, never per frame.
 */
public final class StatsView {
    private StatsView() {
    }

    public static List<GeneralSection> general(List<GeneralStat> rows, SearchQuery query, SortKey sort,
            boolean descending, boolean hideZeros, UnitGroup group) {
        return general(rows, StatsSearch.basic(query), sort, descending, hideZeros, group);
    }

    public static List<GeneralSection> general(List<GeneralStat> rows, StatsSearch search, SortKey sort,
            boolean descending, boolean hideZeros, UnitGroup group) {
        Comparator<GeneralStat> comparator = valueComparator(sort == SortKey.VALUE ? GeneralStat::value : null,
                descending, GeneralStat::sortName, GeneralStat::id);
        // Eligible: the group and hide-zeros filters, before the search; the search only narrows them.
        List<GeneralStat> eligible = new ArrayList<>();
        for (GeneralStat row : rows) {
            if ((group.unit() == null || group.unit() == row.unit()) && (!hideZeros || row.value() != 0)) {
                eligible.add(row);
            }
        }
        Set<GeneralStat> found = Collections.newSetFromMap(new IdentityHashMap<>());
        found.addAll(search.general(eligible));
        List<GeneralSection> sections = new ArrayList<>();
        for (StatUnit unit : StatUnit.values()) {
            List<GeneralStat> matching = new ArrayList<>();
            for (GeneralStat row : eligible) {
                if (row.unit() == unit && found.contains(row)) {
                    matching.add(row);
                }
            }
            if (!matching.isEmpty()) {
                matching.sort(comparator);
                sections.add(new GeneralSection(unit, matching));
            }
        }
        return sections;
    }

    public static List<ItemStat> items(List<ItemStat> rows, SearchQuery query, SortKey sort, boolean descending,
            boolean hideZeros) {
        return items(rows, StatsSearch.basic(query), sort, descending, hideZeros);
    }

    public static List<ItemStat> items(List<ItemStat> rows, StatsSearch search, SortKey sort, boolean descending,
            boolean hideZeros) {
        ItemColumn column = sort.column();
        List<ItemStat> eligible = new ArrayList<>();
        for (ItemStat row : rows) {
            if (!hideZeros || column == null || row.value(column) > 0) {
                eligible.add(row);
            }
        }
        List<ItemStat> out = new ArrayList<>(search.items(eligible));
        out.sort(itemComparator(column, descending));
        return out;
    }

    public static List<MobStat> mobs(List<MobStat> rows, SearchQuery query, SortKey sort, boolean descending,
            boolean hideZeros) {
        return mobs(rows, StatsSearch.basic(query), sort, descending, hideZeros);
    }

    public static List<MobStat> mobs(List<MobStat> rows, StatsSearch search, SortKey sort, boolean descending,
            boolean hideZeros) {
        @Nullable ToIntFunction<MobStat> value = switch (sort) {
            case KILLED -> MobStat::killed;
            case KILLED_BY -> MobStat::killedBy;
            default -> null;
        };
        List<MobStat> eligible = new ArrayList<>();
        for (MobStat row : rows) {
            if (!hideZeros || value == null || value.applyAsInt(row) > 0) {
                eligible.add(row);
            }
        }
        List<MobStat> out = new ArrayList<>(search.mobs(eligible));
        out.sort(valueComparator(value, descending, MobStat::sortName, MobStat::id));
        return out;
    }

    private static Comparator<ItemStat> itemComparator(@Nullable ItemColumn column, boolean descending) {
        Comparator<ItemStat> byName = Comparator.comparing(ItemStat::sortName).thenComparing(ItemStat::id);
        if (column == null) {
            return descending
                    ? Comparator.comparing(ItemStat::sortName, Comparator.reverseOrder()).thenComparing(ItemStat::id)
                    : byName;
        }
        Comparator<ItemStat> byValue = (a, b) -> {
            int va = a.value(column);
            int vb = b.value(column);
            if (va < 0 && vb < 0) {
                return 0;
            }
            if (va < 0) {
                return 1; // not applicable: always last
            }
            if (vb < 0) {
                return -1;
            }
            return descending ? Integer.compare(vb, va) : Integer.compare(va, vb);
        };
        return byValue.thenComparing(byName);
    }

    private static <T> Comparator<T> valueComparator(@Nullable ToIntFunction<T> value, boolean descending,
            Function<T, String> name, Function<T, String> id) {
        Comparator<T> byName = Comparator.comparing(name).thenComparing(id);
        if (value == null) {
            return descending ? Comparator.comparing(name, Comparator.<String>reverseOrder()).thenComparing(id) : byName;
        }
        Comparator<T> byValue = Comparator.comparingInt(value);
        return (descending ? byValue.reversed() : byValue).thenComparing(byName);
    }
}
