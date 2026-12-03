package unified.qol.core.companion;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import unified.protocol.ProtocolLimits;
import unified.protocol.wire.FrameCarrier;

/**
 * QoL's {@code unified:companion} payload: one protocol frame as raw bytes. Unified Server Fabric declares the same
 * channel with its own record; in singleplayer whichever mod registers first owns the codec, so the type parameter is
 * the {@link CustomPacketPayload} interface and frames are always read through {@link FrameCarrier}.
 */
record CompanionPayload(byte[] frame) implements CustomPacketPayload, FrameCarrier {
    static final Type<CustomPacketPayload> TYPE = new Type<>(Identifier.parse(ProtocolLimits.CHANNEL));

    /** One byte more than the largest frame, so an oversized frame is still recognized as too large. */
    static final int MAX_READ = ProtocolLimits.MAX_CLIENTBOUND_FRAME + 1;

    /** Never throws while decoding (that would disconnect); the protocol codec rejects invalid frames afterwards. */
    static final StreamCodec<FriendlyByteBuf, CustomPacketPayload> CODEC = StreamCodec.of(
            (buf, payload) -> buf.writeBytes(((FrameCarrier) payload).frame()),
            buf -> {
                int readable = buf.readableBytes();
                byte[] bytes = new byte[Math.min(readable, MAX_READ)];
                buf.readBytes(bytes);
                buf.skipBytes(readable - bytes.length);
                return new CompanionPayload(bytes);
            });

    @Override
    public Type<CustomPacketPayload> type() {
        return TYPE;
    }

    /** Registers both play directions unless Unified Server Fabric, in this process, already did. */
    static void register(Logger logger) {
        try {
            PayloadTypeRegistry.serverboundPlay().register(TYPE, CODEC);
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
