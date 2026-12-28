package unified.server.forge;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.network.Channel;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.ChannelListManager;
import net.minecraftforge.network.ConnectionType;
import net.minecraftforge.network.NetworkContext;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.server.permission.PermissionAPI;
import net.minecraftforge.server.permission.events.PermissionGatherEvent;
import net.minecraftforge.server.permission.handler.DefaultPermissionHandler;
import net.minecraftforge.server.permission.nodes.PermissionNode;
import net.minecraftforge.server.permission.nodes.PermissionTypes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.protocol.NamespacedId;
import unified.protocol.server.CompanionDiagnostics.Check;
import unified.protocol.wire.FrameCarrier;
import unified.release.Platform;
import unified.server.common.AdminCommands;
import unified.server.common.CompanionHost;
import unified.server.common.OperatorLevel;
import unified.server.common.CompanionPayload;
import unified.server.common.PacketOrder;

/**
 * Unified Server on Forge. Everything it decides is in {@link CompanionHost}, shared with Fabric and NeoForge; this
 * class forwards Forge's events and answers what the host asks of the loader.
 *
 * <p>Dedicated servers only. In a client's process Unified Client owns the {@code unified:companion} channel and its own
 * integrated-server host answers; there this mod is inert.
 *
 * <p>Forge collects channels once, before a server starts, and announces them to Forge clients only, so this class
 * announces its channel to every other client when the player joins. As on NeoForge the channel stays announced while
 * the companion is disabled. Its frames are then dropped, and a client stays client-only
 * after its handshake gets no answer. The channel is optional: any client may join.
 */
@Mod(CompanionHost.MOD_ID)
public final class UnifiedServerForge {
    private static final Logger LOGGER = LoggerFactory.getLogger(CompanionHost.MOD_ID);

    public UnifiedServerForge() {
        if (FMLEnvironment.dist.isDedicatedServer()) {
            install();
        }
    }

    private static void install() {
        ForgeLoader loader = new ForgeLoader();
        CompanionHost host = new CompanionHost(loader, LOGGER);
        // Clientbound frames are only encoded here, so the read limit is the serverbound one in both directions. The
        // version is Forge's own of the channel, as Unified Client's; the protocol negotiates its own.
        loader.channel = ChannelBuilder.named(CompanionPayload.TYPE.id()).networkProtocolVersion(1).optional()
                .payloadChannel().play().bidirectional()
                .add(CompanionPayload.TYPE, CompanionPayload.SERVERBOUND_CODEC.<RegistryFriendlyByteBuf>cast(),
                        (payload, context) -> receive(host, payload, context)).build();
        RegisterCommandsEvent.BUS.addListener(event -> AdminCommands.register(event.getDispatcher(), host));
        PermissionGatherEvent.Nodes.BUS.addListener(event -> event.addNodes(List.copyOf(loader.nodes.values())));
        ServerAboutToStartEvent.BUS.addListener(event -> host.starting(event.getServer()));
        ServerStoppedEvent.BUS.addListener(event -> host.stopped());
        TickEvent.ServerTickEvent.Post.BUS.addListener(event -> host.ticked());
        PlayerEvent.PlayerLoggedInEvent.BUS.addListener(event -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                Connection connection = player.connection.getConnection();
                if (NetworkContext.get(connection).getType() == ConnectionType.VANILLA) {
                    ChannelListManager.addChannels(connection, CompanionPayload.TYPE.id());
                }
            }
        });
        PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(event -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                host.disconnected(player);
            }
        });
    }

    /**
     * On the network thread; the frame is handled on the server thread after every packet that arrived before it. Not
     * Forge's {@code addMain}, which does not keep that order.
     */
    private static void receive(CompanionHost host, CustomPacketPayload payload, CustomPayloadEvent.Context context) {
        context.setPacketHandled(true);
        ServerPlayer player = context.getSender();
        if (player != null && payload instanceof FrameCarrier carrier) {
            PacketOrder.onServer(player.level().getServer(), context.getConnection().getPacketListener(),
                    () -> host.receive(player, carrier.frame()));
        }
    }

    private static final class ForgeLoader implements CompanionHost.Loader {
        /** The permission nodes, registered once per server start; other permissions are never asked for. */
        private final Map<Identifier, PermissionNode<Boolean>> nodes = CompanionHost.PERMISSIONS.entrySet().stream()
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey,
                        e -> node(e.getKey(), e.getValue())));
        private volatile Channel<CustomPacketPayload> channel;
        private volatile boolean receiving;

        private static PermissionNode<Boolean> node(Identifier name, OperatorLevel fallback) {
            return new PermissionNode<>(name, PermissionTypes.BOOLEAN,
                    (player, id, context) -> player != null && EraCommandPermissions.has(player, fallback));
        }

        @Override
        public String name() {
            return "Unified Server Forge";
        }

        @Override
        public NamespacedId id() {
            return NamespacedId.of("unified", "forge");
        }

        @Override
        public Platform releasePlatform() {
            return Platform.FORGE;
        }

        @Override
        public String version() {
            return modVersion(CompanionHost.MOD_ID);
        }

        @Override
        public Path configDir() {
            return FMLPaths.CONFIGDIR.get();
        }

        @Override
        public String versions() {
            return "Forge %s server, Forge " + modVersion("forge");
        }

        @Override
        public boolean receiving() {
            return channel != null && receiving;
        }

        @Override
        public boolean channelRegistered() {
            return channel != null;
        }

        @Override
        public void receiving(boolean enabled) {
            receiving = enabled;
        }

        @Override
        public boolean canSend(ServerPlayer player) {
            return player.connection != null
                    && channel.isRemotePresent(player.connection.getConnection());
        }

        @Override
        public void send(ServerPlayer player, byte[] frame) {
            if (canSend(player)) {
                channel.send(new CompanionPayload(frame), PacketDistributor.PLAYER.with(player));
            }
        }

        /**
         * A permissions mod decides for a player; Forge's default handler knows operator levels only, which the
         * command source itself carries (also for the console and for commands run as another source).
         */
        @Override
        public Predicate<CommandSourceStack> permission(Identifier permission, OperatorLevel fallback) {
            PermissionNode<Boolean> node = nodes.get(permission);
            return source -> {
                ServerPlayer player = source.getPlayer();
                Identifier handler = PermissionAPI.getActivePermissionHandler();
                return player == null || handler == null || handler.equals(DefaultPermissionHandler.IDENTIFIER)
                        ? EraCommandPermissions.has(source, fallback) : PermissionAPI.getPermission(player, node);
            };
        }

        @Override
        public Predicate<CommandSourceStack> commandPermission(Identifier permission, OperatorLevel fallback) {
            return EraCommandPermissions.of(permission(permission, fallback), fallback);
        }

        @Override
        public List<Check> checks() {
            // The core is a library in this mod's JAR and runs this very check.
            return List.of(Check.pass("Companion core", "inside this mod's JAR"),
                    Check.pass("Runtime dependencies", "forge " + modVersion("forge")));
        }

        private static String modVersion(String id) {
            return EraMods.mod(id).map(mod -> mod.getModInfo().getVersion().toString())
                    .orElse("not loaded");
        }
    }
}
