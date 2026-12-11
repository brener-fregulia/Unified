package unified.protocol;

/**
 * Capability identifiers. Trial spawner cooldown (SC2) and Shulker summary (SC8) have providers; the others are
 * reserved and advertised by nothing. Labels shown to players are translation keys in the client, never these ids.
 */
public final class Capabilities {
    private Capabilities() {
    }

    /** Exact trial spawner cooldown as a {@code unified.protocol.time.TimedSnapshot}. */
    public static final NamespacedId TRIAL_SPAWNER_COOLDOWN = NamespacedId.of("unified", "trial_spawner_cooldown");
    /** A placed Shulker Box's summarized contents ({@code unified.protocol.capability.ShulkerBoxSummary}, SC8). */
    public static final NamespacedId SHULKER_SUMMARY = NamespacedId.of("unified", "shulker_summary");
    /** Owner UUID of a tamed entity whose owner is not synced (horse family). */
    public static final NamespacedId TAME_OWNER = NamespacedId.of("unified", "tame_owner");
    /** An owner's name from the server's local profile cache; never a web lookup. */
    public static final NamespacedId OWNER_NAME = NamespacedId.of("unified", "owner_name");
}
