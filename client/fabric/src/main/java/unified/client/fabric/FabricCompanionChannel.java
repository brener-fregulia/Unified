package unified.client.fabric;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.client.CompanionChannel;
import unified.client.CompanionPayload;
import unified.protocol.ProtocolLimits;
import unified.protocol.wire.FrameCarrier;

/** The companion channel over Fabric API networking. */
final class FabricCompanionChannel implements CompanionChannel {
    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified");

    /** Both play directions, unless Unified Server Fabric, in this process, already did. */
    @Override
    public void register() {
        try {
            PayloadTypeRegistry.serverboundPlay().register(CompanionPayload.TYPE, CompanionPayload.SERVERBOUND_CODEC);
        } catch (IllegalArgumentException alreadyRegistered) {
            LOGGER.debug("Serverbound {} already registered by another Unified mod", ProtocolLimits.CHANNEL);
        }
        try {
            PayloadTypeRegistry.clientboundPlay().register(CompanionPayload.TYPE, CompanionPayload.CODEC);
        } catch (IllegalArgumentException alreadyRegistered) {
            LOGGER.debug("Clientbound {} already registered by another Unified mod", ProtocolLimits.CHANNEL);
        }
    }

    @Override
    public boolean canSend() {
        return ClientPlayNetworking.canSend(CompanionPayload.TYPE);
    }

    @Override
    public void send(byte[] frame) {
        ClientPlayNetworking.send(new CompanionPayload(frame));
    }

    /** Registered while connected, Fabric announces the receiver to the server at once. */
    @Override
    public void onClientFrame(Consumer<byte[]> receiver) {
        ClientPlayNetworking.registerGlobalReceiver(CompanionPayload.TYPE, (payload, context) -> {
            if (payload instanceof FrameCarrier carrier) {
                receiver.accept(carrier.frame());
            }
        });
    }

    /** The receiver is registered per connection, so the channel is announced only to a player the host accepts. */
    @Override
    public void host(Host host) {
        ServerPlayConnectionEvents.INIT.register((handler, server) -> {
            BiConsumer<ServerPlayer, byte[]> receiver = host.joined(handler.player, server);
            if (receiver != null) {
                ServerPlayNetworking.registerReceiver(handler, CompanionPayload.TYPE, (payload, context) -> {
                    if (payload instanceof FrameCarrier carrier) {
                        receiver.accept(context.player(), carrier.frame());
                    }
                });
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> host.left(handler.player, server));
        ServerTickEvents.END_SERVER_TICK.register(host::ticked);
        ServerLifecycleEvents.SERVER_STOPPED.register(host::stopped);
    }

    @Override
    public void sendTo(ServerPlayer player, byte[] frame) {
        if (ServerPlayNetworking.canSend(player, CompanionPayload.TYPE)) {
            ServerPlayNetworking.send(player, new CompanionPayload(frame));
        }
    }
}
