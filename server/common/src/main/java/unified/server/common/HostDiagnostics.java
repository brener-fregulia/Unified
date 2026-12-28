package unified.server.common;

import java.util.List;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.CompanionDiagnostics;
import unified.protocol.server.CompanionEndpoint;
import unified.protocol.server.LiveConfig;

/**
 * The mod loader side of {@code /unified} (SC7): reads the running server, the loader's channel and the live endpoint
 * each time a command runs. Read-only; server thread (Minecraft runs commands there).
 */
final class HostDiagnostics implements CompanionDiagnostics.Source {
    private final CompanionHost host;
    private final MinecraftServer server;

    HostDiagnostics(CompanionHost host, MinecraftServer server) {
        this.host = host;
        this.server = server;
    }

    /** SA4.1: the live permission check, for {@code /unified player}; null on the integrated host or offline. */
    @Override
    public Boolean shulkerAccessPermission(UUID id) {
        if (!server.isDedicatedServer()) {
            return null;
        }
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        return player == null ? null : host.shulkerPermission().test(player.createCommandSourceStack());
    }

    @Override
    public String companionName() {
        return host.loader().name();
    }

    @Override
    public String companionVersion() {
        return host.loader().version();
    }

    @Override
    public String platform() {
        return host.loader().versions().formatted(server.isDedicatedServer() ? "dedicated" : "integrated");
    }

    @Override
    public String minecraftVersion() {
        return SharedConstants.getCurrentVersion().name();
    }

    @Override
    public CompanionConfig.Loaded config() {
        return host.live().loaded();
    }

    @Override
    public String updateStatus() {
        return host.updateStatus();
    }

    @Override
    public LiveConfig liveConfig() {
        return host.live();
    }

    @Override
    public CompanionEndpoint<?> endpoint() {
        CompanionServer running = CompanionHost.current();
        return running == null ? null : running.endpoint();
    }

    @Override
    public boolean incomingChannelRegistered() {
        return host.loader().receiving();
    }

    @Override
    public boolean outgoingChannelRegistered() {
        return host.loader().channelRegistered();
    }

    @Override
    public List<CompanionDiagnostics.Check> platformChecks() {
        return host.loader().checks();
    }

    @Override
    public CompanionDiagnostics.OnlinePlayer player(String name) {
        ServerPlayer player = server.getPlayerList().getPlayerByName(name);
        return player == null ? null : new CompanionDiagnostics.OnlinePlayer(Players.name(player.getGameProfile()),
                player.getUUID(), host.loader().canSend(player));
    }
}
