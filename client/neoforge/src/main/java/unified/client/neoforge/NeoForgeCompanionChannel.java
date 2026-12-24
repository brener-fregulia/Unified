package unified.client.neoforge;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.jspecify.annotations.Nullable;
import unified.client.CompanionChannel;
import unified.client.CompanionPayload;
import unified.protocol.wire.FrameCarrier;

/**
 * The companion channel over NeoForge's payload registry. The channel is optional, so it never decides whether a
 * connection succeeds. NeoForge registers payloads once, before the client starts, and announces them on every
 * connection: unlike Fabric it cannot wait until a feature wants the companion or leave out one player. A frame for
 * nobody is dropped, so a LAN guest without a companion gets no answer, as from any server without one.
 */
final class NeoForgeCompanionChannel implements CompanionChannel {
    /** NeoForge's version of the registration; the companion protocol negotiates its own in its first messages. */
    private static final String REGISTRATION = "1";

    private volatile @Nullable Consumer<byte[]> client;
    /** The accepted players' receivers: changed on the server thread, read by {@link #canSend} too. */
    private final Map<UUID, BiConsumer<ServerPlayer, byte[]>> players = new ConcurrentHashMap<>();

    NeoForgeCompanionChannel(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar(REGISTRATION).optional()
                .playBidirectional(CompanionPayload.TYPE, CompanionPayload.CODEC, this::onServer, this::onClient));
    }

    private void onServer(CustomPacketPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player && payload instanceof FrameCarrier carrier) {
            BiConsumer<ServerPlayer, byte[]> receiver = players.get(player.getUUID());
            if (receiver != null) {
                receiver.accept(player, carrier.frame());
            }
        }
    }

    private void onClient(CustomPacketPayload payload, IPayloadContext context) {
        Consumer<byte[]> receiver = client;
        if (receiver != null && payload instanceof FrameCarrier carrier) {
            receiver.accept(carrier.frame());
        }
    }

    /** Done in the constructor: NeoForge asks for payloads before the client starts. */
    @Override
    public void register() {
    }

    @Override
    public boolean canSend() {
        Minecraft minecraft = Minecraft.getInstance();
        var connection = minecraft.getConnection();
        if (minecraft.hasSingleplayerServer() && (minecraft.player == null || !players.containsKey(minecraft.player.getUUID()))) {
            return false; // our own integrated server, and its companion did not accept us
        }
        return connection != null && NetworkRegistry.hasChannel(connection, CompanionPayload.TYPE.id());
    }

    @Override
    public void send(byte[] frame) {
        ClientPacketDistributor.sendToServer(new CompanionPayload(frame));
    }

    @Override
    public void onClientFrame(Consumer<byte[]> receiver) {
        client = receiver;
    }

    /** Unified Server for NeoForge runs on dedicated servers only. */
    @Override
    public boolean serverCompanionServes() {
        return false;
    }

    @Override
    public void host(Host host) {
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                BiConsumer<ServerPlayer, byte[]> receiver = host.joined(player, player.level().getServer());
                if (receiver != null) {
                    players.put(player.getUUID(), receiver);
                }
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                players.remove(player.getUUID());
                host.left(player, player.level().getServer());
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> host.ticked(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            players.clear();
            host.stopped(event.getServer());
        });
    }

    @Override
    public void sendTo(ServerPlayer player, byte[] frame) {
        if (NetworkRegistry.hasChannel(player.connection, CompanionPayload.TYPE.id())) {
            PacketDistributor.sendToPlayer(player, new CompanionPayload(frame));
        }
    }
}
