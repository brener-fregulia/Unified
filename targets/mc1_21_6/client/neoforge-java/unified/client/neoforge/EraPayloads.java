package unified.client.neoforge;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.DirectionalPayloadHandler;
import net.neoforged.neoforge.network.handling.IPayloadHandler;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** NeoForge's payload registration, whose shape differs between releases (before 21.7). */
final class EraPayloads {
    private EraPayloads() {
    }

    static <T extends CustomPacketPayload> void both(PayloadRegistrar registrar, CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec, IPayloadHandler<T> server, IPayloadHandler<T> client) {
        registrar.playBidirectional(type, codec, new DirectionalPayloadHandler<>(client, server));
    }

    static void send(CustomPacketPayload payload) {
        PacketDistributor.sendToServer(payload);
    }
}
