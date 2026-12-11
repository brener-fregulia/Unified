package unified.server;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawnerStateData;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.CompanionDiagnostics;
import unified.protocol.server.CompanionDiagnostics.Check;
import unified.protocol.server.CompanionEndpoint;
import unified.server.mixin.TrialSpawnerCooldownAccessor;

/**
 * The Fabric side of {@code /unified} (SC7): reads the running server, Fabric's receiver registry and the live endpoint
 * each time a command runs. Read-only; server thread (Minecraft runs commands there).
 */
final class FabricDiagnostics implements CompanionDiagnostics.Source {
    /** Fabric API modules the companion uses at run time. */
    static final List<String> DEPENDENCIES = List.of("fabric-networking-api-v1", "fabric-lifecycle-events-v1",
            "fabric-command-api-v2", "fabric-permission-api-v1");

    private final MinecraftServer server;

    FabricDiagnostics(MinecraftServer server) {
        this.server = server;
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
        if (config().config().trialSpawnerCooldown()) {
            checks.add(trialSpawnerAccessor());
        }
        checks.add(dependencies());
        return checks;
    }

    /** The Mixin accessor {@link TrialSpawnerProvider} reads through is applied (no block is read). */
    static Check trialSpawnerAccessor() {
        String name = "Provider trial_spawner_cooldown";
        return TrialSpawnerCooldownAccessor.class.isAssignableFrom(TrialSpawnerStateData.class)
                ? Check.pass(name, "cooldown accessor applied to TrialSpawnerStateData")
                : Check.fail(name, "cooldown accessor not applied (Mixin failure)");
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
