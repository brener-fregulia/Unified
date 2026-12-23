package unified.qol.feature.enhancedstats;

import java.util.List;
import org.jspecify.annotations.Nullable;

/** The three vanilla tabs, with the sorts each one offers (Q-ES1 persists the choice per tab). */
public enum StatsTab {
    GENERAL("general", List.of(SortKey.NAME, SortKey.VALUE)),
    ITEMS("items", List.of(SortKey.NAME, SortKey.MINED, SortKey.BROKEN, SortKey.CRAFTED, SortKey.USED,
            SortKey.PICKED_UP, SortKey.DROPPED)),
    MOBS("mobs", List.of(SortKey.NAME, SortKey.KILLED, SortKey.KILLED_BY));

    private final String id;
    private final List<SortKey> sorts;

    StatsTab(String id, List<SortKey> sorts) {
        this.id = id;
        this.sorts = sorts;
    }

    public String id() {
        return id;
    }

    public List<SortKey> sorts() {
        return sorts;
    }

    public static @Nullable StatsTab byId(@Nullable String id) {
        for (StatsTab tab : values()) {
            if (tab.id.equals(id)) {
                return tab;
            }
        }
        return null;
    }
}
