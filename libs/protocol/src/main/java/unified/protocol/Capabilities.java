package unified.protocol;

/**
 * Capability identifiers, each with a provider: trial spawner cooldown (SC2), Shulker summary (SC8) and entity owner
 * (TI-O1). {@code unified:tame_owner} and {@code unified:owner_name}, reserved since SC1 and never advertised, were
 * retired by TI-O1 [Approved 2026-12-13, D1]: a client that meets them in a WELCOME ignores them like any unknown id. Labels shown to players are translation keys in the client, never these ids.
 */
public final class Capabilities {
    private Capabilities() {
    }

    /** Exact trial spawner cooldown as a {@code unified.protocol.time.TimedSnapshot}. */
    public static final NamespacedId TRIAL_SPAWNER_COOLDOWN = NamespacedId.of("unified", "trial_spawner_cooldown");
    /** A placed Shulker Box's summarized contents ({@code unified.protocol.capability.ShulkerBoxSummary}, SC8). */
    public static final NamespacedId SHULKER_SUMMARY = NamespacedId.of("unified", "shulker_summary");
    /**
     * The owner of a targeted tamed animal ({@code unified.protocol.capability.EntityOwner}, TI-O1): owner UUID and,
     * when the policy allows, a name from the server's local cache; never a web lookup, never keyed by a UUID.
     */
    public static final NamespacedId ENTITY_OWNER = NamespacedId.of("unified", "entity_owner");
}
