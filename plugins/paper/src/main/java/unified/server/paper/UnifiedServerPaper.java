package unified.server.paper;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.util.List;
import java.util.Set;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;
import org.slf4j.Logger;
import unified.protocol.MonotonicClock;
import unified.protocol.server.AdminCommand;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.CompanionDiagnostics;
import unified.protocol.server.ConfigFile;
import unified.protocol.server.CompanionEndpoint;

/**
 * Unified Server Paper: the optional server companion as an ordinary Paper plugin (SC4). Speaks the same protocol as
 * Unified Server Fabric through the shared {@link CompanionEndpoint}; this class is only the Paper transport, the
 * player identity and the lifecycle.
 *
 * <p>Transport: the Bukkit plugin messaging channel {@code unified:companion}. Registering it as incoming makes Paper
 * announce it to every joining client in a {@code minecraft:register} payload, which is how a Fabric client learns
 * that the server can receive it (Fabric's {@code ClientPlayNetworking.canSend}); Paper sends a reply only to a
 * client that announced the channel itself, so clients without Unified are never sent anything.
 *
 * <p>Threads (verified in Paper 26.3 build 273): {@code ServerCommonPacketListenerImpl.handleCustomPayload} hops to
 * the server thread ({@code PacketUtils.ensureRunningOnSameThread}) before Paper dispatches to plugin listeners, so
 * {@link PaperCompanion#onPluginMessageReceived} runs on the main thread, like Fabric's handlers; nothing is rescheduled and no
 * queue of our own exists. A message seen off the main thread (another server software) is dropped, never processed.
 *
 * <p>Administration (SC7, SC9.1): {@code /unified} ({@link PaperAdminCommand}) is registered even when the companion is
 * disabled, so an administrator can see why. {@code /unified config set} and {@code /unified reload} change the
 * configuration live through {@link PaperRuntime}, which also starts and stops the companion when {@code enabled}
 * changes.
 */
public final class UnifiedServerPaper extends JavaPlugin {
    /** The companion's own policy file in the plugin's data folder (Q-SC11). */
    public static final String CONFIG_FILE = "config.json";

    private PaperRuntime runtime;

    @Override
    public void onEnable() {
        Logger logger = getSLF4JLogger();
        CompanionConfig.Loaded config = CompanionConfig.loadReport(getDataFolder().toPath().resolve(CONFIG_FILE),
                PaperRuntime.PARSER);
        config.warnings().forEach(logger::warn);
        runtime = new PaperRuntime(this, logger, config, ConfigFile.FILES, MonotonicClock.system());
        runtime.start();
        // Disabled: nothing registered, so the channel is never announced and clients stay client-only.
        // As offered: without the trial spawner timer of Paper's API (before 1.21.4) the line does not name it.
        CompanionConfig.Loaded offered = new CompanionConfig.Loaded(config.file(),
                PaperCompanion.available(config.config()), config.origin(), config.warnings());
        logger.info(CompanionDiagnostics.startupLine(PaperDiagnostics.NAME, getPluginMeta().getVersion(), offered));
        String notice = CompanionDiagnostics.shulkerNotice(PaperDiagnostics.NAME, config.config());
        if (notice != null) {
            logger.warn(notice);
        }
        registerCommands(logger);
    }

    private void registerCommands(Logger logger) {
        PaperRuntime r = runtime;
        PaperAdminCommand command = new PaperAdminCommand(new PaperDiagnostics(this, () -> r.live().loaded(),
                r::companion, r::live, r::shulkerAccessCheck, r::shulkerAccessProblem, r::updateStatus));
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> {
            Set<String> labels = event.registrar().register(AdminCommand.LABEL,
                    "Unified Server diagnostics and configuration", List.of(), command);
            if (labels.contains(AdminCommand.LABEL)) {
                command.label(AdminCommand.LABEL);
                logger.info("Commands: /{} and /{} (permission {})", AdminCommand.LABEL, PaperAdminCommand.NAMESPACED,
                        PaperAdminCommand.PERMISSION);
            } else {
                command.label(PaperAdminCommand.NAMESPACED);
                logger.warn("/{} belongs to another plugin; use /{} (permission {})", AdminCommand.LABEL,
                        PaperAdminCommand.NAMESPACED, PaperAdminCommand.PERMISSION);
            }
        });
    }

    @Override
    public void onDisable() {
        getServer().getMessenger().unregisterIncomingPluginChannel(this);
        getServer().getMessenger().unregisterOutgoingPluginChannel(this);
        HandlerList.unregisterAll(this);
        PaperCompanion companion = runtime == null ? null : runtime.stop();
        if (companion != null) {
            CompanionEndpoint<Player> endpoint = companion.endpoint();
            // Counters only (no names, payloads or provider data): what the companion did during this run.
            CompanionEndpoint.Stats s = endpoint.stats();
            getSLF4JLogger().info("Unified Server Paper stopped; {} open sessions dropped (queries {}, answered {},"
                    + " busy {}, dropped {}, ignored {}, malformed {}, {} ms processing)", endpoint.sessionCount(),
                    s.queries(), s.answered(), s.busy(), s.dropped(), s.ignored(), s.malformed(),
                    s.processedNanos() / 1_000_000);
            endpoint.clear();
        }
    }
}
