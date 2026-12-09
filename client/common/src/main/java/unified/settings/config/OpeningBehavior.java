package unified.settings.config;

import org.jspecify.annotations.Nullable;

/** What the workspace shows when it opens without a contextual feature (unified-settings-integration.md §22). */
public enum OpeningBehavior {
    HOME("home"),
    LAST_FEATURE("last_feature");

    private final String id;

    OpeningBehavior(String id) {
        this.id = id;
    }

    /** The value stored in the preferences file. */
    public String id() {
        return id;
    }

    /** The value stored as {@code id}, or null for anything else. */
    public static @Nullable OpeningBehavior fromId(@Nullable String id) {
        for (OpeningBehavior behavior : values()) {
            if (behavior.id.equals(id)) {
                return behavior;
            }
        }
        return null;
    }
}
