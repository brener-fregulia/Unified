package unified.qol.feature.enhancedstats;

import java.util.List;

/** The Items tab's statistic columns, in vanilla's order. */
public enum ItemColumn {
    MINED("mined"),
    BROKEN("broken"),
    CRAFTED("crafted"),
    USED("used"),
    PICKED_UP("picked_up"),
    DROPPED("dropped");

    /** Every column in order, without the copy {@code values()} makes (read while drawing). */
    public static final List<ItemColumn> ENTRIES = List.of(values());

    private final String id;

    ItemColumn(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }
}
