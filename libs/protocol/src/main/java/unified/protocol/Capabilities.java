package unified.protocol;

/**
 * Reserved capability identifiers. Identifiers only: no provider exists yet (SC5), and none of them is advertised by
 * anything in this library. Labels shown to players are translation keys in the client, never these ids.
 */
public final class Capabilities {
    private Capabilities() {
    }

    /** Exact trial spawner cooldown as a {@code unified.protocol.time.TimedSnapshot}. */
    public static final NamespacedId TRIAL_SPAWNER_COOLDOWN = NamespacedId.of("unified", "trial_spawner_cooldown");
    /** Owner UUID of a tamed entity whose owner is not synced (horse family). */
    public static final NamespacedId TAME_OWNER = NamespacedId.of("unified", "tame_owner");
    /** An owner's name from the server's local profile cache; never a web lookup. */
    public static final NamespacedId OWNER_NAME = NamespacedId.of("unified", "owner_name");
}
