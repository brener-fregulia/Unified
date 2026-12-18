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
    /**
     * Progress of a targeted block ({@code unified.protocol.capability.BlockProgress}, TI-B1): furnace family and
     * brewing stand countdowns, beehive occupants, comparator output and lectern page. Never items or book text.
     */
    public static final NamespacedId BLOCK_PROGRESS = NamespacedId.of("unified", "block_progress");
    /**
     * Timers of a targeted mob ({@code unified.protocol.capability.EntityTimers}, TI-E1): growing up, breeding
     * cooldown, love, zombie villager conversion, egg or scute, villager restocks, age lock.
     */
    public static final NamespacedId ENTITY_TIMERS = NamespacedId.of("unified", "entity_timers");
    /** SC9.2 extension capability: the server may send {@code OFFER_CHANGED}. Never queried like a provider. */
    public static final NamespacedId OFFER_CHANGED = NamespacedId.of("unified", "offer_changed");
    /** SC9.2 extension capability: the client may send {@code SCHEMAS}. */
    public static final NamespacedId SCHEMAS = NamespacedId.of("unified", "schemas");
    /** SC9.2 extension capability: typed administration requests ({@code ADMIN_REQUEST}, {@code ADMIN_RESULT}). */
    public static final NamespacedId ADMIN = NamespacedId.of("unified", "admin");
    /** SA2 extension capability: Shulker Access ({@code SA_*} frames; shulker-access-protocol-v1-draft.md). */
    public static final NamespacedId SHULKER_ACCESS = NamespacedId.of("unified", "shulker_access");
    /**
     * SA3.4 extension capability (Q-SA33-1): single-item transfers between a box's contents and the player's
     * inventory ({@code QUICK_MOVE_OUT} and {@code QUICK_MOVE_IN} with amount one and explicit endpoints). Negotiated
     * on its own, beside {@link #SHULKER_ACCESS} of any schema; without it those frames are refused.
     */
    public static final NamespacedId SHULKER_SINGLE_TRANSFER = NamespacedId.of("unified", "shulker_single_transfer");
    /**
     * SA3.5 extension capability (Q-SA34-2): {@code SWAP_PLAYER}, a vanilla-equivalent exchange between one box cell
     * and a hotbar slot or the offhand (number keys and the offhand key). Negotiated on its own beside
     * {@link #SHULKER_ACCESS}; without it op 7 is refused.
     */
    public static final NamespacedId SHULKER_PLAYER_SWAP = NamespacedId.of("unified", "shulker_player_swap");
    /**
     * SA3.5 extension capability (Q-SA34-2): {@code SA_SPREAD}, vanilla's left-drag even split of the cursor over a
     * set of box cells and player storage slots, applied as one atomic operation. Negotiated on its own beside
     * {@link #SHULKER_ACCESS}; without it the frame is refused.
     */
    public static final NamespacedId SHULKER_SPREAD = NamespacedId.of("unified", "shulker_spread");
}
