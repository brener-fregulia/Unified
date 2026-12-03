package unified.protocol;

import java.util.UUID;
import unified.protocol.ProtocolException.Reason;

/**
 * The identity of a queried target. A block is its position plus the block type the client sees there; an entity is
 * its network id plus its UUID and type. The expected type lets the server reject a replaced target, and the client
 * pairs every query with its own target generation ({@code unified.protocol.request.TargetKey}), so matching
 * coordinates alone never make a response valid.
 */
public sealed interface Target permits Target.Block, Target.Entity {
    TargetKind kind();

    /** A block position and the block type id the client expects there. */
    record Block(int x, int y, int z, NamespacedId blockType) implements Target {
        public Block {
            if (Math.abs((long) x) > ProtocolLimits.MAX_HORIZONTAL_COORDINATE
                    || Math.abs((long) z) > ProtocolLimits.MAX_HORIZONTAL_COORDINATE
                    || y < ProtocolLimits.MIN_Y || y > ProtocolLimits.MAX_Y) {
                throw new ProtocolException(Reason.BAD_TARGET, "block position out of range");
            }
            if (blockType == null) {
                throw new ProtocolException(Reason.BAD_TARGET, "no block type");
            }
        }

        @Override
        public TargetKind kind() {
            return TargetKind.BLOCK;
        }
    }

    /** An entity: network id (reused by Minecraft), UUID (not reused) and type id. */
    record Entity(int networkId, UUID uuid, NamespacedId entityType) implements Target {
        public Entity {
            if (networkId < 0) {
                throw new ProtocolException(Reason.BAD_TARGET, "negative network id");
            }
            if (uuid == null || (uuid.getMostSignificantBits() == 0 && uuid.getLeastSignificantBits() == 0)) {
                throw new ProtocolException(Reason.BAD_UUID, "nil entity UUID");
            }
            if (entityType == null) {
                throw new ProtocolException(Reason.BAD_TARGET, "no entity type");
            }
        }

        @Override
        public TargetKind kind() {
            return TargetKind.ENTITY;
        }
    }
}
