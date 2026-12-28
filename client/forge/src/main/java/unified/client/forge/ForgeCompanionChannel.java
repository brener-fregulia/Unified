package unified.client.forge;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.network.Channel;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.ChannelListManager;
import net.minecraftforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;
import unified.client.CompanionChannel;
import unified.client.CompanionPayload;
import unified.protocol.wire.FrameCarrier;
import unified.server.common.PacketOrder;

/**
 * The companion channel as an optional Forge payload channel, so it never decides whether a connection succeeds. As on
 * NeoForge it is registered once, before the client starts, and announced on every connection. A frame for nobody is
 * dropped, so a LAN guest without a companion gets no answer, as from any server without one.
 */
final class ForgeCompanionChannel implements CompanionChannel {
    private final Channel<CustomPacketPayload> channel;

    private volatile @Nullable Consumer<byte[]> client;
    /** Client thread: the connection this channel was last announced on during play. */
    private WeakReference<Connection> announced = new WeakReference<>(null);
    /** The accepted players' receivers: changed on the server thread, read by {@link #canSend} too. */
    private final Map<UUID, BiConsumer<ServerPlayer, byte[]>> players = new ConcurrentHashMap<>();

    ForgeCompanionChannel() {
        channel = ChannelBuilder.named(CompanionPayload.TYPE.id()).networkProtocolVersion(1).optional()
                .payloadChannel().play().bidirectional()
                .add(CompanionPayload.TYPE, CompanionPayload.CODEC.<RegistryFriendlyByteBuf>cast(), this::received).build();
    }

    /** On the network thread. Not Forge's {@code addMain}: it does not keep the order of the connection's packets. */
    private void received(CustomPacketPayload payload, CustomPayloadEvent.Context context) {
        context.setPacketHandled(true);
        ServerPlayer sender = context.isClientSide() ? null : context.getSender();
        if (!context.isClientSide() && sender == null) {
            return;
        }
        Runnable work = () -> handle(payload, context);
        if (sender == null) {
            ForgeBuses.clientInOrder(context.getConnection().getPacketListener(), work);
        } else {
            PacketOrder.onServer(sender.level().getServer(), context.getConnection().getPacketListener(), work);
        }
    }

    /** On the receiving side's main thread, after every packet that arrived before. */
    private void handle(CustomPacketPayload payload, CustomPayloadEvent.Context context) {
        if (!(payload instanceof FrameCarrier carrier)) {
            return;
        }
        if (context.isClientSide()) {
            Consumer<byte[]> receiver = client;
            if (receiver != null) {
                receiver.accept(carrier.frame());
            }
            return;
        }
        ServerPlayer player = context.getSender();
        BiConsumer<ServerPlayer, byte[]> receiver = player == null ? null : players.get(player.getUUID());
        if (receiver != null) {
            receiver.accept(player, carrier.frame());
        }
    }

    /** Done in the constructor: Forge collects channels before the client starts. */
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
        return connection != null && channel.isRemotePresent(connection.getConnection());
    }

    /**
     * Forge announces its channels once per connection, usually while it is being configured. Fabric keeps the channels
     * of that phase apart from those of play and would never answer, so the first frame announces this one again.
     */
    @Override
    public void send(byte[] frame) {
        Connection connection = Objects.requireNonNull(Minecraft.getInstance().getConnection()).getConnection();
        if (announced.get() != connection) {
            announced = new WeakReference<>(connection);
            ChannelListManager.removeChannels(connection, CompanionPayload.TYPE.id());
            ChannelListManager.addChannels(connection, CompanionPayload.TYPE.id());
        }
        channel.send(new CompanionPayload(frame), PacketDistributor.SERVER.noArg());
    }

    @Override
    public void onClientFrame(Consumer<byte[]> receiver) {
        client = receiver;
    }

    @Override
    public void host(Host host) {
        PlayerEvent.PlayerLoggedInEvent.BUS.addListener(event -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                BiConsumer<ServerPlayer, byte[]> receiver = host.joined(player, player.level().getServer());
                if (receiver != null) {
                    players.put(player.getUUID(), receiver);
                }
            }
        });
        PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(event -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                players.remove(player.getUUID());
                host.left(player, player.level().getServer());
            }
        });
        TickEvent.ServerTickEvent.Post.BUS.addListener(event -> host.ticked(ForgeBuses.server(event)));
        ServerStoppedEvent.BUS.addListener(event -> {
            players.clear();
            host.stopped(event.getServer());
        });
    }

    @Override
    public void sendTo(ServerPlayer player, byte[] frame) {
        if (channel.isRemotePresent(player.connection.getConnection())) {
            channel.send(new CompanionPayload(frame), PacketDistributor.PLAYER.with(player));
        }
    }
}
