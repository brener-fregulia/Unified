package unified.server;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.protocol.NamespacedId;
import unified.protocol.ProtocolLimits;
import unified.protocol.server.CompanionDiagnostics.Check;
import unified.protocol.wire.FrameCarrier;
import unified.release.Platform;
import unified.server.common.AdminCommands;
import unified.server.common.CompanionHost;
import unified.server.common.OperatorLevel;
import unified.server.common.CompanionPayload;
import unified.server.common.PacketOrder;

/**
 * Unified Server Fabric entrypoint. Runs on dedicated servers and in the client process (for its integrated server);
 * touches no client class. Everything it decides is in {@link CompanionHost}, shared with NeoForge; this class forwards
 * Fabric's events and answers what the host asks of the loader. The channel's receiver is what announces
 * {@code unified:companion} to clients, and all work happens only when a player sends a frame.
 *
 * <p>{@code /unified} is registered even when the companion is disabled. Enabling or disabling it live registers or
 * unregisters the receiver; Fabric then announces or withdraws the channel to connected players (verified in
 * fabric-networking-api-v1 6.4.1 bytecode).
 */
public final class UnifiedServerFabric implements ModInitializer {
    static final Logger LOGGER = LoggerFactory.getLogger(CompanionHost.MOD_ID);

    @Override
    public void onInitialize() {
        // Payload types are inert: only the receiver announces the channel, so registering them always is harmless and
        // lets the companion be enabled live.
        registerPayload();
        CompanionHost host = new CompanionHost(new Fabric(), LOGGER);
        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) ->
                AdminCommands.register(dispatcher, host));
        ServerLifecycleEvents.SERVER_STARTING.register(host::starting);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> host.stopped());
        ServerTickEvents.END_SERVER_TICK.register(server -> host.ticked());
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> host.disconnected(handler.player));
    }

    /** Registers both play directions unless another Unified mod in this process already did. */
    private static void registerPayload() {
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

    private static final class Fabric implements CompanionHost.Loader {
        /** Fabric API modules the companion uses at run time. */
        private static final List<String> DEPENDENCIES = Stream.concat(EraPermissions.MODULES.stream(),
                Stream.of("fabric-networking-api-v1", "fabric-lifecycle-events-v1", "fabric-command-api-v2")).toList();

        @Override
        public String name() {
            return "Unified Server Fabric";
        }

        @Override
        public NamespacedId id() {
            return NamespacedId.of("unified", "fabric");
        }

        @Override
        public Platform releasePlatform() {
            return Platform.FABRIC;
        }

        @Override
        public String version() {
            return FabricLoader.getInstance().getModContainer(CompanionHost.MOD_ID)
                    .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("unknown");
        }

        @Override
        public Path configDir() {
            return FabricLoader.getInstance().getConfigDir();
        }

        @Override
        public String versions() {
            return "Fabric %s server, Fabric Loader " + modVersion("fabricloader") + ", Fabric API "
                    + modVersion("fabric-api");
        }

        @Override
        public boolean receiving() {
            return ServerPlayNetworking.getGlobalReceivers().contains(CompanionPayload.TYPE.id());
        }

        /** Registered before the host starts, by this mod or another Unified mod in this process. */
        @Override
        public boolean channelRegistered() {
            return true;
        }

        /** Disabled: no receiver, so the channel is not announced and clients stay client-only. */
        @Override
        public void receiving(boolean enabled) {
            if (receiving()) {
                ServerPlayNetworking.unregisterGlobalReceiver(CompanionPayload.TYPE.id());
            }
            if (enabled) {
                // Fabric API runs this between ticks, possibly before a click that arrived earlier: back into the queue.
                ServerPlayNetworking.registerGlobalReceiver(CompanionPayload.TYPE, (payload, context) -> {
                    if (payload instanceof FrameCarrier carrier) {
                        PacketOrder.onServer(context.server(), context.player().connection,
                                () -> CompanionHost.instance().receive(context.player(), carrier.frame()));
                    }
                });
            }
        }

        @Override
        public boolean canSend(ServerPlayer player) {
            return ServerPlayNetworking.canSend(player, CompanionPayload.TYPE);
        }

        @Override
        public void send(ServerPlayer player, byte[] frame) {
            if (canSend(player)) {
                ServerPlayNetworking.send(player, new CompanionPayload(frame));
            }
        }

        @Override
        public Predicate<CommandSourceStack> permission(Identifier permission, OperatorLevel fallback) {
            return EraPermissions.require(permission, fallback);
        }

        @Override
        public List<Check> checks() {
            return List.of(core(), dependencies());
        }

        private static String modVersion(String id) {
            return FabricLoader.getInstance().getModContainer(id)
                    .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("not loaded");
        }

        /** The companion core in use: Fabric Loader keeps one nested copy when Unified Client is installed too (SC8). */
        private static Check core() {
            String id = "unified_server_common";
            return FabricLoader.getInstance().isModLoaded(id)
                    ? Check.pass("Companion core", id + " " + modVersion(id) + " (shared with Unified Client's host)")
                    : Check.fail("Companion core", id + " not loaded");
        }

        private static Check dependencies() {
            List<String> found = new ArrayList<>();
            List<String> missing = new ArrayList<>();
            for (String id : DEPENDENCIES) {
                if (FabricLoader.getInstance().isModLoaded(id)) {
                    found.add(id + " " + modVersion(id));
                } else {
                    missing.add(id);
                }
            }
            return missing.isEmpty() ? Check.pass("Runtime dependencies", String.join(", ", found))
                    : Check.fail("Runtime dependencies", "missing " + String.join(", ", missing));
        }
    }
}
