package unified.server.common;

/**
 * The operator level that decides without a permissions mod. Unified's own type because Minecraft names these levels
 * only since 1.21.11; each loader turns {@link #id} into its Minecraft's check.
 */
public enum OperatorLevel {
    GAMEMASTERS(2), ADMINS(3), OWNERS(4);

    private final int id;

    OperatorLevel(int id) {
        this.id = id;
    }

    /** Vanilla's {@code op-permission-level} number. */
    public int id() {
        return id;
    }
}
