package unified.protocol.capability;

import java.util.UUID;
import unified.protocol.Capabilities;
import unified.protocol.NamespacedId;
import unified.protocol.ProtocolException;
import unified.protocol.ProtocolException.Reason;
import unified.protocol.Revision;
import unified.protocol.TargetKind;
import unified.protocol.message.Grant;
import unified.protocol.wire.WireReader;
import unified.protocol.wire.WireWriter;

/**
 * Data of {@code unified:entity_owner}, schema 1 (TI-O1): the owner of one targeted tamed animal. Entity-targeted only:
 * the client names the animal, never a UUID to resolve, so no UUID-to-name lookup service exists.
 *
 * <p>Wire layout: {@code bool owned}; when owned, {@code uuid owner} and {@code bool hasName}; when it has a name,
 * {@code string(16) name}. At most 35 bytes. {@code owner} is for client-side matching (the local player, session
 * memory) and is never displayed. {@code name} comes only from the owner online on the server or the server's own
 * local user cache, and only when the policy discloses names; it is absent otherwise, never guessed.
 *
 * <p>Revision: 64-bit FNV-1a of the encoded data, as for {@link ShulkerBoxSummary}.
 */
public record EntityOwner(boolean owned, UUID owner, String name) {
    public static final NamespacedId ID = Capabilities.ENTITY_OWNER;
    public static final int SCHEMA = 1;
    public static final Grant GRANT = new Grant(ID, SCHEMA, TargetKind.ENTITY);
    /** Vanilla player names are at most 16 characters; schema 1 carries at most 16 UTF-8 bytes. */
    public static final int MAX_NAME_BYTES = 16;
    static final int MAX_BYTES = 1 + 16 + 1 + 1 + MAX_NAME_BYTES;

    public EntityOwner {
        if (!owned && (owner != null || name != null)) {
            throw new ProtocolException(Reason.BAD_VALUE, "owner data without an owner");
        }
        if (owned && (owner == null || (owner.getMostSignificantBits() == 0 && owner.getLeastSignificantBits() == 0))) {
            throw new ProtocolException(Reason.BAD_UUID, "nil owner");
        }
        if (name != null && (name.isBlank() || name.getBytes(java.nio.charset.StandardCharsets.UTF_8).length
                > MAX_NAME_BYTES)) {
            throw new ProtocolException(Reason.BAD_VALUE, "owner name");
        }
    }

    public static EntityOwner none() {
        return new EntityOwner(false, null, null);
    }

    /** An owned animal; {@code name} is dropped (absent) when it is blank or does not fit schema 1. */
    public static EntityOwner of(UUID owner, String name) {
        boolean fits = name != null && !name.isBlank()
                && name.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= MAX_NAME_BYTES;
        return new EntityOwner(true, owner, fits ? name : null);
    }

    /** The same owner without the name (the policy does not disclose names). */
    public EntityOwner withoutName() {
        return owned ? new EntityOwner(true, owner, null) : this;
    }

    public byte[] encode() {
        WireWriter out = new WireWriter(MAX_BYTES);
        out.bool(owned);
        if (owned) {
            out.uuid(owner);
            out.bool(name != null);
            if (name != null) {
                out.string(name, MAX_NAME_BYTES);
            }
        }
        return out.toByteArray();
    }

    public static EntityOwner decode(byte[] data) {
        WireReader in = new WireReader(data);
        boolean owned = in.bool();
        UUID owner = null;
        String name = null;
        if (owned) {
            owner = in.uuid();
            if (in.bool()) {
                name = in.string(MAX_NAME_BYTES);
            }
        }
        in.end();
        return new EntityOwner(owned, owner, name);
    }

    public Revision revision() {
        return Revision.of(ShulkerBoxSummary.fingerprint(encode()));
    }
}
