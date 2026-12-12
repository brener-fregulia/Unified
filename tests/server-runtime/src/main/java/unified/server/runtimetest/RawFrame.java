package unified.server.runtimetest;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import unified.protocol.ProtocolLimits;
import unified.protocol.wire.FrameCarrier;

/** Any frame on the companion channel; Unified Client's registered codec writes {@link FrameCarrier#frame()} as is. */
record RawFrame(byte[] frame) implements CustomPacketPayload, FrameCarrier {
    private static final Type<CustomPacketPayload> TYPE = new Type<>(Identifier.parse(ProtocolLimits.CHANNEL));

    @Override
    public Type<CustomPacketPayload> type() {
        return TYPE;
    }
}
