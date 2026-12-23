package unified.qol.core;

/**
 * How finished a feature is (docs/development/build-profiles.md). Declared explicitly by each feature; never inferred
 * from its age, version, tests or specification status. It decides which builds may contain the feature
 * ({@link BuildProfile}) and says nothing about release qualification.
 */
public enum FeatureMaturity {
    /** Runs whenever the player's choice and compatibility allow it. */
    STABLE,
    /**
     * Runs only while the global "Enable experimental features" preference (Unified Settings Home) is on, and then
     * only when the player's own choice allows it. The gate never changes the stored choice.
     */
    EXPERIMENTAL,
    /** Approved for preview builds only; there it is gated like {@link #EXPERIMENTAL}. */
    PREVIEW,
    /** Unfinished; exists in development runs only. */
    INTERNAL;

    /** Whether the global experimental preference must be on for the feature to run. */
    public boolean gated() {
        return this == EXPERIMENTAL || this == PREVIEW;
    }
}
