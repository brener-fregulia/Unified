package unified.qol.feature.enhancedstats;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The screen preferences remembered between sessions (Q-ES1): the last tab, hide zeros, and each tab's view. Stored as
 * the feature's {@code last_tab} and {@code hide_zeros} settings and its {@code view} map (one entry per tab;
 * enhanced-statistics-v1.md §7). Reading is lenient: an unknown tab, a sort a tab does not offer, or a missing entry
 * falls back to the default, so an edited or older configuration never breaks the screen. Immutable.
 */
public final class StatsPrefs {
    public static final String SORT = "sort";
    public static final String DESCENDING = "descending";
    public static final String GROUP = "group";

    /** Alphabetical, ascending, all groups: the approved default order for every tab. */
    public static final TabView DEFAULT_VIEW = new TabView(SortKey.NAME, false, UnitGroup.ALL);

    public static final StatsPrefs DEFAULTS = new StatsPrefs(StatsTab.GENERAL, false, Map.of());

    private final StatsTab tab;
    private final boolean hideZeros;
    /** Every tab, in {@link StatsTab} order. */
    private final Map<StatsTab, TabView> views;

    /** @param views each tab's view; a tab without one gets {@link #DEFAULT_VIEW} */
    public StatsPrefs(StatsTab tab, boolean hideZeros, Map<StatsTab, TabView> views) {
        this.tab = tab;
        this.hideZeros = hideZeros;
        Map<StatsTab, TabView> all = new EnumMap<>(StatsTab.class);
        for (StatsTab t : StatsTab.values()) {
            TabView v = views.get(t);
            all.put(t, v == null ? DEFAULT_VIEW : v);
        }
        this.views = all;
    }

    public StatsTab tab() {
        return tab;
    }

    public boolean hideZeros() {
        return hideZeros;
    }

    public TabView view(StatsTab tab) {
        return views.get(tab);
    }

    public StatsPrefs withTab(StatsTab tab) {
        return new StatsPrefs(tab, hideZeros, views);
    }

    public StatsPrefs withHideZeros(boolean hide) {
        return new StatsPrefs(tab, hide, views);
    }

    public StatsPrefs withView(StatsTab tab, TabView view) {
        Map<StatsTab, TabView> next = new EnumMap<>(views);
        next.put(tab, view);
        return new StatsPrefs(this.tab, hideZeros, next);
    }

    /**
     * The {@code view} map setting's value: {@code {tab: {sort, descending, group}}}, every tab present, tabs and
     * fields in this order (the configuration file keeps it).
     */
    public Map<String, Map<String, Object>> viewSetting() {
        Map<String, Map<String, Object>> out = new LinkedHashMap<>();
        for (StatsTab t : StatsTab.values()) {
            TabView v = view(t);
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put(SORT, v.sort().id());
            entry.put(DESCENDING, v.descending());
            entry.put(GROUP, v.group().id());
            out.put(t.id(), entry);
        }
        return out;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof StatsPrefs p && p.tab == tab && p.hideZeros == hideZeros && p.views.equals(views);
    }

    @Override
    public int hashCode() {
        return List.of(tab, hideZeros, views).hashCode();
    }

    /** Reads the stored settings leniently (see the class comment). */
    public static StatsPrefs read(@Nullable String lastTab, boolean hideZeros,
            @Nullable Map<String, Map<String, Object>> view) {
        Map<StatsTab, TabView> views = new EnumMap<>(StatsTab.class);
        for (StatsTab tab : StatsTab.values()) {
            Map<String, Object> entry = view == null ? null : view.get(tab.id());
            if (entry == null) {
                continue;
            }
            SortKey sort = SortKey.byId(entry.get(SORT) instanceof String s ? s : null);
            if (sort == null || !tab.sorts().contains(sort)) {
                sort = SortKey.NAME;
            }
            boolean descending = entry.get(DESCENDING) instanceof Boolean b && b;
            UnitGroup group = UnitGroup.byId(entry.get(GROUP) instanceof String s ? s : null);
            if (group == null || tab != StatsTab.GENERAL) {
                group = UnitGroup.ALL;
            }
            views.put(tab, new TabView(sort, descending, group));
        }
        StatsTab tab = StatsTab.byId(lastTab);
        return new StatsPrefs(tab == null ? StatsTab.GENERAL : tab, hideZeros, views);
    }
}
