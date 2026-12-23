package unified.qol.feature.enhancedstats;

import org.jspecify.annotations.Nullable;

/** A General-tab filter: every unit group, or one of them. */
public enum UnitGroup {
    ALL("all", null),
    TIME("time", StatUnit.TIME),
    DISTANCE("distance", StatUnit.DISTANCE),
    DAMAGE("damage", StatUnit.DAMAGE),
    COUNT("count", StatUnit.COUNT),
    OTHER("other", StatUnit.OTHER);

    private final String id;
    private final @Nullable StatUnit unit;

    UnitGroup(String id, @Nullable StatUnit unit) {
        this.id = id;
        this.unit = unit;
    }

    public String id() {
        return id;
    }

    /** The one unit shown, or null for every unit. */
    public @Nullable StatUnit unit() {
        return unit;
    }

    public static @Nullable UnitGroup byId(@Nullable String id) {
        for (UnitGroup group : values()) {
            if (group.id.equals(id)) {
                return group;
            }
        }
        return null;
    }
}
