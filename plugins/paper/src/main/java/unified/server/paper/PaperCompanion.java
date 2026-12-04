package unified.server.paper;

import java.util.UUID;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.slf4j.Logger;
import unified.protocol.MonotonicClock;
import unified.protocol.ProtocolLimits;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.CompanionEndpoint;
import unified.protocol.server.RateLimitedLog;
import unified.protocol.server.TargetChecks;

/**
 * The Paper platform for the shared {@link CompanionEndpoint}: the plugin-message listener, the quit listener, player
 * identity and transport. Owned by {@link UnifiedServerPaper}; kept apart from the {@code JavaPlugin} so the
 * development-only benchmark (SC4.1) can drive exactly this path through Paper's own {@code Messenger}.
 *
 * <p>Main thread only (verified: Paper dispatches plugin messages there); no locks, no queue.
 */
final class PaperCompanion implements PluginMessageListener, Listener, CompanionEndpoint.Platform<Player> {
    private final Plugin owner;
    private final CompanionConfig config;
    private final CompanionEndpoint<Player> endpoint;

    PaperCompanion(Plugin owner, CompanionConfig config, Logger logger, MonotonicClock clock) {
        this.owner = owner;
        this.config = config;
        RateLimitedLog log = new RateLimitedLog(new RateLimitedLog.Sink() {
            @Override
            public void warn(String line) {
                logger.warn(line);
            }

            @Override
            public void info(String line) {
                logger.info(line);
            }
        }, config.logRejections(), MonotonicClock.system());
        this.endpoint = new CompanionEndpoint<>(config, clock, log, this);
    }

    /** Registers the channel and listeners with {@code owner}'s server. */
    void register() {
        owner.getServer().getMessenger().registerIncomingPluginChannel(owner, ProtocolLimits.CHANNEL, this);
        owner.getServer().getMessenger().registerOutgoingPluginChannel(owner, ProtocolLimits.CHANNEL);
        owner.getServer().getPluginManager().registerEvents(this, owner);
    }

    CompanionEndpoint<Player> endpoint() {
        return endpoint;
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!ProtocolLimits.CHANNEL.equals(channel) || !owner.getServer().isPrimaryThread() || !player.isOnline()) {
            // Not on the main thread: never touch the world from here. Offline: no session nothing would remove.
            return;
        }
        endpoint.receive(player, message, owner.getServer().getCurrentTick());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        endpoint.disconnect(event.getPlayer().getUniqueId());
    }

    /** Identity from the server's own connection, never from the frame. */
    @Override
    public UUID id(Player player) {
        return player.getUniqueId();
    }

    @Override
    public String name(Player player) {
        return player.getName();
    }

    @Override
    public TargetChecks checks(Player player) {
        return new PaperTargetChecks(player, config);
    }

    @Override
    public void send(Player player, byte[] frame) {
        // Paper delivers only if the client announced the channel itself (a Unified client always does).
        player.sendPluginMessage(owner, ProtocolLimits.CHANNEL, frame);
    }
}
