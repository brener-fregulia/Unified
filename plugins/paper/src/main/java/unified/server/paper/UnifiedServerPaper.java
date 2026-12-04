package unified.server.paper;

import com.google.gson.Gson;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;
import org.slf4j.Logger;
import unified.protocol.MonotonicClock;
import unified.protocol.server.CompanionConfig;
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
 */
public final class UnifiedServerPaper extends JavaPlugin {
    /** The companion's own policy file in the plugin's data folder (Q-SC11). */
    public static final String CONFIG_FILE = "config.json";

    private PaperCompanion companion;

    @Override
    public void onEnable() {
        Logger logger = getSLF4JLogger();
        CompanionConfig config = CompanionConfig.load(getDataFolder().toPath().resolve(CONFIG_FILE),
                json -> new Gson().fromJson(json, Object.class), logger::warn);
        if (!config.enabled()) {
            // Nothing registered: the channel is never announced and clients stay client-only.
            logger.info("Unified Server Paper is disabled by {}", CONFIG_FILE);
            return;
        }
        companion = new PaperCompanion(this, config, logger, MonotonicClock.system());
        companion.register();
        logger.info("Unified Server Paper enabled (trial spawner cooldown {})",
                config.trialSpawnerCooldown() ? "on" : "off");
    }

    @Override
    public void onDisable() {
        getServer().getMessenger().unregisterIncomingPluginChannel(this);
        getServer().getMessenger().unregisterOutgoingPluginChannel(this);
        HandlerList.unregisterAll(this);
        if (companion != null) {
            CompanionEndpoint<Player> endpoint = companion.endpoint();
            // Counters only (no names, payloads or provider data): what the companion did during this run.
            CompanionEndpoint.Stats s = endpoint.stats();
            getSLF4JLogger().info("Unified Server Paper stopped; {} open sessions dropped (queries {}, answered {},"
                    + " busy {}, dropped {}, ignored {}, malformed {}, {} ms processing)", endpoint.sessionCount(),
                    s.queries(), s.answered(), s.busy(), s.dropped(), s.ignored(), s.malformed(),
                    s.processedNanos() / 1_000_000);
            endpoint.clear();
            companion = null;
        }
    }
}
