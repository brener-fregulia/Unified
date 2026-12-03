package unified.server;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import org.slf4j.Logger;
import unified.protocol.ProtocolLimits;
import unified.protocol.wire.FrameCarrier;

/**
 * The {@code unified:companion} payload: one protocol frame as raw bytes. The type parameter is the
 * {@link CustomPacketPayload} interface, not this record, because in singleplayer Unified: QoL may have registered the
 * channel first with its own record; every reader therefore goes through {@link FrameCarrier}.
 */
public record CompanionPayload(byte[] frame) implements CustomPacketPayload, FrameCarrier {
    public static final Type<CustomPacketPayload> TYPE = new Type<>(Identifier.parse(ProtocolLimits.CHANNEL));

    /** Bytes kept from one payload: one more than the largest frame, so the protocol still sees it as too large. */
    static final int MAX_READ = ProtocolLimits.MAX_CLIENTBOUND_FRAME + 1;

    /**
     * Never throws while decoding (a decoding exception would disconnect the sender): the bytes are copied up to
     * {@link #MAX_READ} and the rest is skipped; {@code unified.protocol.message.Codec} rejects what is invalid.
     */
    static final StreamCodec<FriendlyByteBuf, CustomPacketPayload> CODEC = codec(MAX_READ);

    /**
     * Serverbound frames are at most 256 bytes, so a server keeps at most 257 (SC3.1): an oversized payload costs a
     * 257-byte copy on the network thread, not 4 KiB, and is rejected later by its length alone.
     */
    static final StreamCodec<FriendlyByteBuf, CustomPacketPayload> SERVERBOUND_CODEC =
            codec(ProtocolLimits.MAX_SERVERBOUND_FRAME + 1);

    private static StreamCodec<FriendlyByteBuf, CustomPacketPayload> codec(int maxRead) {
        return StreamCodec.of(
                (buf, payload) -> buf.writeBytes(((FrameCarrier) payload).frame()),
                buf -> {
                    int readable = buf.readableBytes();
                    byte[] bytes = new byte[Math.min(readable, maxRead)];
                    buf.readBytes(bytes);
                    buf.skipBytes(readable - bytes.length);
                    return new CompanionPayload(bytes);
                });
    }

    @Override
    public Type<CustomPacketPayload> type() {
        return TYPE;
    }

    /** Registers both play directions unless another Unified mod in this process already did. */
    static void register(Logger logger) {
        try {
            PayloadTypeRegistry.serverboundPlay().register(TYPE, SERVERBOUND_CODEC);
        } catch (IllegalArgumentException alreadyRegistered) {
            logger.debug("Serverbound {} already registered by another Unified mod", ProtocolLimits.CHANNEL);
        }
        try {
            PayloadTypeRegistry.clientboundPlay().register(TYPE, CODEC);
        } catch (IllegalArgumentException alreadyRegistered) {
            logger.debug("Clientbound {} already registered by another Unified mod", ProtocolLimits.CHANNEL);
        }
    }
}
