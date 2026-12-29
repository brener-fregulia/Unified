package unified.server.paper;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.bukkit.Server;
import org.bukkit.block.TrialSpawner;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import unified.protocol.ProtocolLimits;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.CompanionDiagnostics;
import unified.protocol.server.CompanionDiagnostics.Check;
import unified.protocol.server.CompanionEndpoint;
import unified.protocol.server.LiveConfig;

/**
 * The Paper side of {@code /unified} (SC7): reads the running server, the plugin's own channel registrations and the
 * live endpoint each time a command runs. Read-only; main thread (Paper runs commands there).
 */
final class PaperDiagnostics implements CompanionDiagnostics.Source {
    static final String NAME = "Unified Server Paper";

    private final Plugin owner;
    private final Supplier<CompanionConfig.Loaded> config;
    private final Supplier<PaperCompanion> companion;
    private final Supplier<LiveConfig> live;
    /** SA4: the Shulker Access check while the provider is on, else null. */
    private final Supplier<Check> shulkerAccess;
    /** SA4.1: why Shulker Access is requested but not attached, else null. */
    private final Supplier<String> shulkerProblem;
    /** UPD2: the update check's status line, or null while it is off. */
    private final Supplier<String> updates;

    PaperDiagnostics(Plugin owner, Supplier<CompanionConfig.Loaded> config, Supplier<PaperCompanion> companion) {
        this(owner, config, companion, () -> null);
    }

    PaperDiagnostics(Plugin owner, Supplier<CompanionConfig.Loaded> config, Supplier<PaperCompanion> companion,
            Supplier<LiveConfig> live) {
        this(owner, config, companion, live, () -> null);
    }

    PaperDiagnostics(Plugin owner, Supplier<CompanionConfig.Loaded> config, Supplier<PaperCompanion> companion,
            Supplier<LiveConfig> live, Supplier<Check> shulkerAccess) {
        this(owner, config, companion, live, shulkerAccess, () -> null);
    }

    PaperDiagnostics(Plugin owner, Supplier<CompanionConfig.Loaded> config, Supplier<PaperCompanion> companion,
            Supplier<LiveConfig> live, Supplier<Check> shulkerAccess, Supplier<String> shulkerProblem) {
        this(owner, config, companion, live, shulkerAccess, shulkerProblem, () -> null);
    }

    PaperDiagnostics(Plugin owner, Supplier<CompanionConfig.Loaded> config, Supplier<PaperCompanion> companion,
            Supplier<LiveConfig> live, Supplier<Check> shulkerAccess, Supplier<String> shulkerProblem,
            Supplier<String> updates) {
        this.updates = updates;
        this.shulkerProblem = shulkerProblem;
        this.owner = owner;
        this.config = config;
        this.companion = companion;
        this.live = live;
        this.shulkerAccess = shulkerAccess;
    }

    /** SA4.1: the live permission check (Bukkit), for {@code /unified player}; null when the player is offline. */
    @Override
    public Boolean shulkerAccessPermission(java.util.UUID id) {
        Player player = owner.getServer().getPlayer(id);
        return player == null ? null : player.hasPermission(unified.server.paper.shulker.PaperShulkerAccess.PERMISSION);
    }

    /** SA4.1: why Shulker Access is requested but not attached (an unqualified build), from the runtime. */
    @Override
    public String shulkerAccessProblem() {
        return shulkerProblem.get();
    }

    @Override
    public String updateStatus() {
        return updates.get();
    }

    @Override
    public LiveConfig liveConfig() {
        return live.get();
    }

    @Override
    public String companionName() {
        return NAME;
    }

    @Override
    public String companionVersion() {
        return owner.getPluginMeta().getVersion();
    }

    @Override
    public String platform() {
        Server server = owner.getServer();
        return server.getName() + " " + server.getVersion();
    }

    @Override
    public String minecraftVersion() {
        return owner.getServer().getMinecraftVersion();
    }

    @Override
    public CompanionConfig.Loaded config() {
        return config.get();
    }

    @Override
    public CompanionEndpoint<?> endpoint() {
        PaperCompanion running = companion.get();
        return running == null ? null : running.endpoint();
    }

    @Override
    public boolean incomingChannelRegistered() {
        return owner.getServer().getMessenger().isIncomingChannelRegistered(owner, ProtocolLimits.CHANNEL);
    }

    @Override
    public boolean outgoingChannelRegistered() {
        return owner.getServer().getMessenger().isOutgoingChannelRegistered(owner, ProtocolLimits.CHANNEL);
    }

    @Override
    public List<Check> platformChecks() {
        List<Check> checks = new ArrayList<>();
        if (config.get().config().trialSpawnerCooldown()) {
            checks.add(trialSpawnerApi());
        }
        checks.add(gson());
        Check access = shulkerAccess.get();
        if (access != null) {
            checks.add(access);
        }
        return checks;
    }

    /** The Paper API calls {@link TrialSpawnerReader} makes exist in the running server (no block is read). */
    static Check trialSpawnerApi() {
        String name = "Provider trial_spawner_cooldown";
        if (!TrialSpawnerTimer.AVAILABLE) {
            return Check.warn(name, "not offered: Paper's API has no trial spawner timer before 1.21.4; clients show "
                    + "what they show without a companion");
        }
        try {
            TrialSpawner.class.getMethod("getCooldownEnd");
            org.bukkit.block.data.type.TrialSpawner.class.getMethod("getTrialSpawnerState");
            org.bukkit.ServerTickManager.class.getMethod("isFrozen");
            return Check.pass(name, "Paper trial spawner API present");
        } catch (NoSuchMethodException | LinkageError e) {
            return Check.fail(name, "Paper trial spawner API missing: " + e);
        }
    }

    static Check gson() {
        try {
            return Check.pass("Runtime dependency Gson", "available ("
                    + new Gson().fromJson("{\"ok\":true}", Object.class).getClass().getSimpleName() + " parser)");
        } catch (RuntimeException | LinkageError e) {
            return Check.fail("Runtime dependency Gson", "unavailable: " + e);
        }
    }

    @Override
    public CompanionDiagnostics.OnlinePlayer player(String name) {
        Player player = owner.getServer().getPlayerExact(name);
        if (player == null) {
            return null;
        }
        return new CompanionDiagnostics.OnlinePlayer(player.getName(), player.getUniqueId(),
                player.getListeningPluginChannels().contains(ProtocolLimits.CHANNEL));
    }
}
