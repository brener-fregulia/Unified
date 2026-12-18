package unified.protocol.negotiation;

import java.util.List;
import unified.protocol.Capabilities;
import unified.protocol.NamespacedId;
import unified.protocol.TargetKind;
import unified.protocol.message.Grant;

/**
 * SC9.2 extension capabilities (administration specification §5.1): announced in {@code WELCOME} like providers, each
 * with its own id and schema, so a V1 peer that does not know an id ignores it (V1 E3). They describe no target, but a
 * grant's kind byte is decoded strictly by every V1 client, so extension grants carry {@link TargetKind#BLOCK}; the
 * kind of an extension grant means nothing and is ignored. A QUERY naming an extension grant is answered
 * {@code UNSUPPORTED}.
 */
public final class Extensions {
    private Extensions() {
    }

    public static final int SCHEMA = 1;
    public static final Grant OFFER_CHANGED = new Grant(Capabilities.OFFER_CHANGED, SCHEMA, TargetKind.BLOCK);
    public static final Grant SCHEMAS = new Grant(Capabilities.SCHEMAS, SCHEMA, TargetKind.BLOCK);
    public static final Grant ADMIN = new Grant(Capabilities.ADMIN, SCHEMA, TargetKind.BLOCK);
    /** SA2: Shulker Access, offered only where an engine is attached (the integrated host's owner in SA2). */
    public static final Grant SHULKER_ACCESS = new Grant(Capabilities.SHULKER_ACCESS, SCHEMA, TargetKind.BLOCK);
    public static final int OBSERVATION_SCHEMA = 2;
    public static final Grant OBSERVATION = new Grant(Capabilities.SHULKER_ACCESS, OBSERVATION_SCHEMA, TargetKind.BLOCK);
    /**
     * SA3.4: single-item transfers (Q-SA33-1), offered only beside Shulker Access by an engine that implements them,
     * and usable only by a client that declared it in SCHEMAS.
     */
    public static final Grant SHULKER_SINGLE_TRANSFER = new Grant(Capabilities.SHULKER_SINGLE_TRANSFER, SCHEMA,
            TargetKind.BLOCK);
    /** SA3.5: hotbar and offhand swaps (Q-SA34-2), like {@link #SHULKER_SINGLE_TRANSFER}. */
    public static final Grant SHULKER_PLAYER_SWAP = new Grant(Capabilities.SHULKER_PLAYER_SWAP, SCHEMA,
            TargetKind.BLOCK);
    /** SA3.5: the atomic even split (Q-SA34-2), like {@link #SHULKER_SINGLE_TRANSFER}. */
    public static final Grant SHULKER_SPREAD = new Grant(Capabilities.SHULKER_SPREAD, SCHEMA, TargetKind.BLOCK);
    public static final List<NamespacedId> IDS = List.of(Capabilities.OFFER_CHANGED, Capabilities.SCHEMAS,
            Capabilities.ADMIN, Capabilities.SHULKER_ACCESS, Capabilities.SHULKER_SINGLE_TRANSFER,
            Capabilities.SHULKER_PLAYER_SWAP, Capabilities.SHULKER_SPREAD);

    public static boolean isExtension(NamespacedId id) {
        return IDS.contains(id);
    }
}
