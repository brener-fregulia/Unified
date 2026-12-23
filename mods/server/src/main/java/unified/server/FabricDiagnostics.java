package unified.server;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.CompanionDiagnostics;
import unified.protocol.server.CompanionDiagnostics.Check;
import unified.protocol.server.CompanionEndpoint;
import unified.protocol.server.LiveConfig;
import unified.server.common.CompanionServer;

/**
 * The Fabric side of {@code /unified} (SC7): reads the running server, Fabric's receiver registry and the live endpoint
 * each time a command runs. Read-only; server thread (Minecraft runs commands there).
 */
final class FabricDiagnostics implements CompanionDiagnostics.Source {
    /** Fabric API modules the companion uses at run time. */
    static final List<String> DEPENDENCIES = java.util.stream.Stream.concat(EraPermissions.MODULES.stream(),
            java.util.stream.Stream.of("fabric-networking-api-v1", "fabric-lifecycle-events-v1", "fabric-command-api-v2"))
            .toList();

    private final MinecraftServer server;

    FabricDiagnostics(MinecraftServer server) {
        this.server = server;
    }

    /** SA4.1: the live permission check, for {@code /unified player}; null on the integrated host or offline. */
    @Override
    public Boolean shulkerAccessPermission(java.util.UUID id) {
        if (!server.isDedicatedServer()) return null;
        net.minecraft.server.level.ServerPlayer player = server.getPlayerList().getPlayer(id);
        return player == null ? null : UnifiedServerFabric.shulkerPermission().test(player.createCommandSourceStack());
    }

    @Override
    public String companionName() {
        return UnifiedServerFabric.NAME;
    }

    @Override
    public String companionVersion() {
        return UnifiedServerFabric.version();
    }

    @Override
    public String platform() {
        return "Fabric " + (server.isDedicatedServer() ? "dedicated" : "integrated") + " server, Fabric Loader "
                + modVersion("fabricloader") + ", Fabric API " + modVersion("fabric-api");
    }

    private static String modVersion(String id) {
        return FabricLoader.getInstance().getModContainer(id)
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("not loaded");
    }

    @Override
    public String minecraftVersion() {
        return SharedConstants.getCurrentVersion().name();
    }

    @Override
    public CompanionConfig.Loaded config() {
        return UnifiedServerFabric.config();
    }

    @Override
    public String updateStatus() {
        return UnifiedServerFabric.updateStatus();
    }

    @Override
    public LiveConfig liveConfig() {
        return UnifiedServerFabric.live();
    }

    @Override
    public CompanionEndpoint<?> endpoint() {
        CompanionServer running = UnifiedServerFabric.current();
        return running == null ? null : running.endpoint();
    }

    @Override
    public boolean incomingChannelRegistered() {
        return ServerPlayNetworking.getGlobalReceivers().contains(CompanionPayload.TYPE.id());
    }

    @Override
    public boolean outgoingChannelRegistered() {
        return UnifiedServerFabric.channelRegistered();
    }

    @Override
    public List<Check> platformChecks() {
        List<Check> checks = new ArrayList<>();
        checks.add(core());
        checks.add(dependencies());
        return checks;
    }

    /** The companion core in use: Fabric Loader keeps one nested copy when Unified Client is installed too (SC8). */
    static Check core() {
        String id = "unified_server_common";
        return FabricLoader.getInstance().isModLoaded(id)
                ? Check.pass("Companion core", id + " " + modVersion(id) + " (shared with Unified Client's host)")
                : Check.fail("Companion core", id + " not loaded");
    }

    static Check dependencies() {
        List<String> found = new ArrayList<>(), missing = new ArrayList<>();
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

    @Override
    public CompanionDiagnostics.OnlinePlayer player(String name) {
        ServerPlayer player = server.getPlayerList().getPlayerByName(name);
        if (player == null) {
            return null;
        }
        return new CompanionDiagnostics.OnlinePlayer(player.getGameProfile().name(), player.getUUID(),
                ServerPlayNetworking.canSend(player, CompanionPayload.TYPE));
    }
}
