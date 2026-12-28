package unified.server.gametest;

/** What this Minecraft can do, for the server game tests (version adapter). */
final class EraRules {
    /** Vanilla cannot lock an animal's age before 26.1 and ignores the AgeLocked tag. */
    static final boolean AGE_LOCK = false;

    private EraRules() {}
}
