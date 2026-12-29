package unified.server.paper;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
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
 *
 * <p><b>Delivery before the client's registration (SC8.1, BUG-SC8-01).</b> Paper delivers a plugin message only on a
 * channel the client has registered ({@code CraftPlayer.sendPluginMessage} drops it silently otherwise; verified in
 * Paper 26.3 build 273). A client may send HELLO before its own {@code minecraft:register} reaches the server (Unified
 * Client builds before SC8.1 did, from Fabric's JOIN callback). The reply is then held, one frame per player, and sent
 * when Paper reports the registration ({@link PlayerRegisterChannelEvent}, main thread), instead of being lost while
 * the server keeps a session.
 */
final class PaperCompanion implements PluginMessageListener, Listener, CompanionEndpoint.Platform<Player> {
    private final Plugin owner;
    private CompanionConfig config;
    private final CompanionEndpoint<Player> endpoint;
    /** The last frame for a player who has not registered the channel yet; at most one per online player. */
    private final Map<UUID, byte[]> held = new HashMap<>();

    PaperCompanion(Plugin owner, CompanionConfig config, Logger logger, MonotonicClock clock) {
        this.owner = owner;
        this.config = available(config);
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
        this.endpoint = new CompanionEndpoint<>(this.config, clock, log, this);
    }

    /** SC9.2: deferred OFFER_CHANGED frames, once per tick (returns at once when none is pending). */
    private org.bukkit.scheduler.BukkitTask ticker;

    /** Registers the channel and listeners with {@code owner}'s server. */
    void register() {
        owner.getServer().getMessenger().registerIncomingPluginChannel(owner, ProtocolLimits.CHANNEL, this);
        owner.getServer().getMessenger().registerOutgoingPluginChannel(owner, ProtocolLimits.CHANNEL);
        owner.getServer().getPluginManager().registerEvents(this, owner);
        ticker = owner.getServer().getScheduler().runTaskTimer(owner, endpoint::tick, 1L, 1L);
    }

    @Override
    public Player online(UUID id) {
        Player player = owner.getServer().getPlayer(id);
        return player != null && player.isOnline() ? player : null;
    }

    /**
     * Withdraws the channel and the listeners (the companion was disabled live, SC9.1). Paper announces plugin channels
     * only when a player joins (verified in Paper 26.3 build 273: {@code PlayerList.placeNewPlayer} calls
     * {@code CraftPlayer.sendSupportedChannels}), so connected clients are not told; the BYE sent first stops them.
     */
    void unregister() {
        if (ticker != null) {
            ticker.cancel();
            ticker = null;
        }
        owner.getServer().getMessenger().unregisterIncomingPluginChannel(owner, ProtocolLimits.CHANNEL, this);
        owner.getServer().getMessenger().unregisterOutgoingPluginChannel(owner, ProtocolLimits.CHANNEL);
        HandlerList.unregisterAll(this);
    }

    /** A configuration changed live (SC9.1): provider checks and the endpoint use it from the next frame. */
    void reconfigure(CompanionConfig config) {
        this.config = available(config);
        endpoint.reconfigure(this.config);
    }

    /** What this server can really answer: a provider its Paper API lacks is not offered, whatever the file says. */
    static CompanionConfig available(CompanionConfig config) {
        return TrialSpawnerTimer.AVAILABLE ? config : config.withTrialSpawnerCooldown(false);
    }

    /** Ends every session with a BYE (live disable). */
    void byeAll() {
        endpoint.byeAll(id -> owner.getServer().getPlayer(id));
        held.clear();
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
        held.remove(event.getPlayer().getUniqueId());
        endpoint.disconnect(event.getPlayer().getUniqueId());
    }

    /** The client registered the channel: send what could not be delivered before, if its session still exists. */
    @EventHandler
    public void onRegisterChannel(PlayerRegisterChannelEvent event) {
        if (!ProtocolLimits.CHANNEL.equals(event.getChannel())) {
            return;
        }
        Player player = event.getPlayer();
        byte[] frame = held.remove(player.getUniqueId());
        if (frame != null && endpoint.hasSession(player.getUniqueId())) {
            player.sendPluginMessage(owner, ProtocolLimits.CHANNEL, frame);
        }
    }

    /** Frames waiting for a client's registration (diagnostics and tests). */
    int heldFrames() {
        return held.size();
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
        // Paper delivers only on a channel the client registered itself; until then the frame is held (see above).
        if (player.getListeningPluginChannels().contains(ProtocolLimits.CHANNEL)) {
            player.sendPluginMessage(owner, ProtocolLimits.CHANNEL, frame);
        } else {
            held.put(player.getUniqueId(), frame);
        }
    }
}
