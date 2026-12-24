package unified.client;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import unified.protocol.ProtocolLimits;
import unified.protocol.wire.FrameCarrier;

/**
 * The client's {@code unified:companion} payload: one protocol frame as raw bytes; each loader's
 * {@link CompanionChannel} registers it. Unified Server Fabric declares the same
 * channel with its own record; in singleplayer whichever mod registers first owns the codec, so the type parameter is
 * the {@link CustomPacketPayload} interface and frames are always read through {@link FrameCarrier}.
 */
public record CompanionPayload(byte[] frame) implements CustomPacketPayload, FrameCarrier {
    public static final Type<CustomPacketPayload> TYPE = new Type<>(Identifier.parse(ProtocolLimits.CHANNEL));

    /** One byte more than the largest frame, so an oversized frame is still recognized as too large. */
    public static final int MAX_READ = ProtocolLimits.MAX_CLIENTBOUND_FRAME + 1;

    /** Never throws while decoding (that would disconnect); the protocol codec rejects invalid frames afterwards. */
    public static final StreamCodec<FriendlyByteBuf, CustomPacketPayload> CODEC = codec(MAX_READ);

    /**
     * Serverbound frames are at most 256 bytes, so a server keeps at most 257 (SC3.1): an oversized payload costs a
     * 257-byte copy on the network thread, not 4 KiB, and is rejected later by its length alone.
     */
    public static final StreamCodec<FriendlyByteBuf, CustomPacketPayload> SERVERBOUND_CODEC =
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
}
