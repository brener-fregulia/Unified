package unified.server.runtimetest;

import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import unified.protocol.NamespacedId;
import unified.protocol.Revision;
import unified.protocol.Target;
import unified.protocol.message.CapabilityQuery;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.Message;

/**
 * Raw companion frames for the flood and malformed-frame checks. The only scenario class that touches the protocol
 * library, which exists only in clients with Unified Client: the scenarios call it only then, so a client without
 * Unified never loads a protocol class. Client thread.
 */
final class Frames {
    private Frames() {
    }

    /** {@code count} trial-spawner queries for (0, 100, 2), ids from {@code firstId}, in this client tick. */
    static void queries(int count, int firstId) {
        for (int i = 0; i < count; i++) {
            ClientPlayNetworking.send(new RawFrame(Codec.encode(new Message.Query(firstId + i,
                    NamespacedId.parse("minecraft:overworld"), new Target.Block(0, 100, 2,
                    NamespacedId.parse("minecraft:trial_spawner")),
                    List.of(new CapabilityQuery(0, Revision.NONE))), Direction.SERVERBOUND)));
        }
    }

    /** {@code count} frames with an unknown message type. */
    static void garbage(int count) {
        for (int i = 0; i < count; i++) {
            ClientPlayNetworking.send(new RawFrame(new byte[] {(byte) 0x7F, 1, 2, 3, (byte) i}));
        }
    }
}
