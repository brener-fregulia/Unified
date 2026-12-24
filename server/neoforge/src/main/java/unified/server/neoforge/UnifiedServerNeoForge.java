package unified.server.neoforge;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionLevel;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import net.neoforged.neoforge.server.permission.PermissionAPI;
import net.neoforged.neoforge.server.permission.events.PermissionGatherEvent;
import net.neoforged.neoforge.server.permission.handler.DefaultPermissionHandler;
import net.neoforged.neoforge.server.permission.nodes.PermissionNode;
import net.neoforged.neoforge.server.permission.nodes.PermissionTypes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.protocol.NamespacedId;
import unified.protocol.server.CompanionDiagnostics.Check;
import unified.protocol.wire.FrameCarrier;
import unified.release.Platform;
import unified.server.common.AdminCommands;
import unified.server.common.CompanionHost;
import unified.server.common.CompanionPayload;

/**
 * Unified Server on NeoForge. Everything it decides is in {@link CompanionHost}, shared with Fabric; this class
 * forwards NeoForge's events and answers what the host asks of the loader.
 *
 * <p>Dedicated servers only. In a client's process Unified Client owns the {@code unified:companion} payload, which
 * NeoForge lets one mod register once, and its own integrated-server host answers; there this mod is inert.
 *
 * <p>NeoForge collects payloads once, before a server starts, and announces them on every connection: unlike on Fabric
 * the channel stays announced while the companion is disabled. Its frames are then dropped, and a client stays
 * client-only after its handshake gets no answer. The registration is optional: any client may join.
 */
@Mod(value = CompanionHost.MOD_ID, dist = Dist.DEDICATED_SERVER)
public final class UnifiedServerNeoForge {
    private static final Logger LOGGER = LoggerFactory.getLogger(CompanionHost.MOD_ID);
    /** NeoForge's version of the registration (as Unified Client's); the protocol negotiates its own version. */
    private static final String REGISTRATION = "1";

    public UnifiedServerNeoForge(IEventBus modBus) {
        NeoForgeLoader loader = new NeoForgeLoader();
        CompanionHost host = new CompanionHost(loader, LOGGER);
        modBus.addListener((RegisterPayloadHandlersEvent event) -> {
            // Clientbound frames are only encoded here, so the read limit is the serverbound one in both directions.
            event.registrar(REGISTRATION).optional().playBidirectional(CompanionPayload.TYPE,
                    CompanionPayload.SERVERBOUND_CODEC, (payload, context) -> receive(host, payload, context),
                    (payload, context) -> { });
            loader.registered = true;
        });
        IEventBus bus = NeoForge.EVENT_BUS;
        bus.addListener((RegisterCommandsEvent event) -> AdminCommands.register(event.getDispatcher(), host));
        bus.addListener((PermissionGatherEvent.Nodes event) -> event.addNodes(List.copyOf(loader.nodes.values())));
        bus.addListener((ServerAboutToStartEvent event) -> host.starting(event.getServer()));
        bus.addListener((ServerStoppedEvent event) -> host.stopped());
        bus.addListener((ServerTickEvent.Post event) -> host.ticked());
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                host.disconnected(player);
            }
        });
    }

    /** Server thread: NeoForge runs play payload handlers there unless asked otherwise. */
    private static void receive(CompanionHost host, CustomPacketPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player && payload instanceof FrameCarrier carrier) {
            host.receive(player, carrier.frame());
        }
    }

    private static final class NeoForgeLoader implements CompanionHost.Loader {
        /** The permission nodes, registered once per server start; other permissions are never asked for. */
        private final Map<Identifier, PermissionNode<Boolean>> nodes = CompanionHost.PERMISSIONS.entrySet().stream()
                .collect(java.util.stream.Collectors.toUnmodifiableMap(Map.Entry::getKey,
                        e -> node(e.getKey(), e.getValue())));
        private volatile boolean registered;
        private volatile boolean receiving;

        private static PermissionNode<Boolean> node(Identifier name, PermissionLevel fallback) {
            Permission level = new Permission.HasCommandLevel(fallback);
            return new PermissionNode<>(name, PermissionTypes.BOOLEAN,
                    (player, id, context) -> player != null && player.permissions().hasPermission(level));
        }

        @Override
        public String name() {
            return "Unified Server NeoForge";
        }

        @Override
        public NamespacedId id() {
            return NamespacedId.of("unified", "neoforge");
        }

        @Override
        public Platform releasePlatform() {
            return Platform.NEOFORGE;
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
            return "NeoForge %s server, NeoForge " + modVersion("neoforge");
        }

        @Override
        public boolean receiving() {
            return registered && receiving;
        }

        @Override
        public boolean channelRegistered() {
            return registered;
        }

        @Override
        public void receiving(boolean enabled) {
            receiving = enabled;
        }

        @Override
        public boolean canSend(ServerPlayer player) {
            return player.connection != null
                    && NetworkRegistry.hasChannel(player.connection, CompanionPayload.TYPE.id());
        }

        @Override
        public void send(ServerPlayer player, byte[] frame) {
            if (canSend(player)) {
                PacketDistributor.sendToPlayer(player, new CompanionPayload(frame));
            }
        }

        /**
         * A permissions mod decides for a player; NeoForge's default handler knows operator levels only, which the
         * command source itself carries (also for the console and for commands run as another source).
         */
        @Override
        public Predicate<CommandSourceStack> permission(Identifier permission, PermissionLevel fallback) {
            PermissionNode<Boolean> node = nodes.get(permission);
            Permission level = new Permission.HasCommandLevel(fallback);
            return source -> {
                ServerPlayer player = source.getPlayer();
                Identifier handler = PermissionAPI.getActivePermissionHandler();
                return player == null || handler == null || handler.equals(DefaultPermissionHandler.IDENTIFIER)
                        ? source.permissions().hasPermission(level) : PermissionAPI.getPermission(player, node);
            };
        }

        @Override
        public Predicate<CommandSourceStack> commandPermission(Identifier permission, PermissionLevel fallback) {
            return EraCommandPermissions.of(permission(permission, fallback), new Permission.HasCommandLevel(fallback));
        }

        @Override
        public List<Check> checks() {
            // The core is a library in this mod's JAR and runs this very check.
            return List.of(Check.pass("Companion core", "inside this mod's JAR"),
                    Check.pass("Runtime dependencies", "neoforge " + modVersion("neoforge")));
        }

        private static String modVersion(String id) {
            return ModList.get().getModContainerById(id).map(mod -> mod.getModInfo().getVersion().toString())
                    .orElse("not loaded");
        }
    }
}
