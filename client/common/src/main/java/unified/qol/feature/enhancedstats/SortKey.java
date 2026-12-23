package unified.qol.feature.enhancedstats;

import org.jspecify.annotations.Nullable;

/** What a list can be sorted by. Each tab accepts a subset ({@link StatsTab#sorts}). */
public enum SortKey {
    NAME("name"),
    VALUE("value"),
    MINED("mined"),
    BROKEN("broken"),
    CRAFTED("crafted"),
    USED("used"),
    PICKED_UP("picked_up"),
    DROPPED("dropped"),
    KILLED("killed"),
    KILLED_BY("killed_by");

    private final String id;

    SortKey(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    /** The Items column this key sorts by, or null. */
    public @Nullable ItemColumn column() {
        for (ItemColumn column : ItemColumn.ENTRIES) {
            if (column.id().equals(id)) {
                return column;
            }
        }
        return null;
    }

    public static @Nullable SortKey byId(@Nullable String id) {
        for (SortKey key : values()) {
            if (key.id.equals(id)) {
                return key;
            }
        }
        return null;
    }
}
