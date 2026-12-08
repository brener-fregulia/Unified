package unified.qol.core;

/**
 * How finished a feature is (docs/architecture/unified-settings-integration.md §23). Declared explicitly by each
 * feature; never inferred from its age, version, tests or specification status.
 */
public enum FeatureMaturity {
    /** Runs whenever the player's choice and compatibility allow it. */
    STABLE,
    /**
     * Runs only while the global "Enable experimental features" preference (Unified Settings Home) is on, and then
     * only when the player's own choice allows it. The gate never changes the stored choice.
     */
    EXPERIMENTAL
}
