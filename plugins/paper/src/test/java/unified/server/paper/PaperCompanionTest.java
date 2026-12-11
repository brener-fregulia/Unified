package unified.server.paper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.slf4j.helpers.NOPLogger;
import unified.protocol.MonotonicClock;
import unified.protocol.ProtocolLimits;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.Message;
import unified.protocol.server.CompanionConfig;

/** The Paper transport guards: main thread only, online players only, the Unified channel only, cleanup on quit. */
class PaperCompanionTest {
    private static final byte[] HELLO = Codec.encode(new Message.Hello(1, 1), Direction.SERVERBOUND);

    private final Fakes fakes = new Fakes();
    private final UUID id = UUID.randomUUID();
    private final List<byte[]> sent = new ArrayList<>();
    private boolean primaryThread = true;
    private boolean online = true;
    /** The channels the client registered (Paper's listening set). */
    private final java.util.Set<String> listening = new java.util.HashSet<>(java.util.Set.of(ProtocolLimits.CHANNEL));

    private final Server server = fakes.of(Server.class, Map.of("isPrimaryThread", a -> primaryThread,
            "getCurrentTick", a -> 100));
    private final Plugin owner = fakes.of(Plugin.class, Map.of("getServer", a -> server));
    private final Player player = fakes.of(Player.class, Map.of("getUniqueId", a -> id, "getName", a -> "Alex",
            "isOnline", a -> online, "getListeningPluginChannels", a -> java.util.Set.copyOf(listening),
            "sendPluginMessage", a -> {
                sent.add((byte[]) a[2]);
                return null;
            }));
    private final PaperCompanion companion = new PaperCompanion(owner, CompanionConfig.defaults(),
            NOPLogger.NOP_LOGGER, MonotonicClock.system());

    @Test
    void aHelloOnTheMainThreadNegotiates() {
        companion.onPluginMessageReceived(ProtocolLimits.CHANNEL, player, HELLO);
        assertTrue(companion.endpoint().hasSession(id));
        assertEquals(1, sent.size());
        assertTrue(Codec.decode(sent.getFirst(), Direction.CLIENTBOUND) instanceof Message.Welcome);
    }

    @Test
    void offTheMainThreadNothingHappens() {
        primaryThread = false;
        companion.onPluginMessageReceived(ProtocolLimits.CHANNEL, player, HELLO);
        assertFalse(companion.endpoint().hasSession(id));
        assertTrue(sent.isEmpty());
    }

    @Test
    void anOfflinePlayerGetsNoSession() {
        online = false;
        companion.onPluginMessageReceived(ProtocolLimits.CHANNEL, player, HELLO);
        assertEquals(0, companion.endpoint().sessionCount());
        assertTrue(sent.isEmpty());
    }

    @Test
    void otherChannelsAreIgnored() {
        companion.onPluginMessageReceived("other:channel", player, HELLO);
        assertEquals(0, companion.endpoint().sessionCount());
        assertTrue(sent.isEmpty());
    }

    @Test
    void quittingClosesTheSession() {
        companion.onPluginMessageReceived(ProtocolLimits.CHANNEL, player, HELLO);
        companion.onQuit(new org.bukkit.event.player.PlayerQuitEvent(player, (net.kyori.adventure.text.Component) null,
                org.bukkit.event.player.PlayerQuitEvent.QuitReason.DISCONNECTED));
        assertFalse(companion.endpoint().hasSession(id));
        assertEquals(0, companion.endpoint().sessionCount());
    }

    // SC8.1 (BUG-SC8-01): a HELLO that arrives before the client's own channel registration.

    private void registerChannel(String channel) {
        listening.add(channel);
        companion.onRegisterChannel(new org.bukkit.event.player.PlayerRegisterChannelEvent(player, channel));
    }

    @Test
    void aWelcomeForAnUnregisteredChannelIsHeldAndDeliveredOnRegistration() {
        listening.clear();
        companion.onPluginMessageReceived(ProtocolLimits.CHANNEL, player, HELLO);
        assertTrue(companion.endpoint().hasSession(id));
        assertTrue(sent.isEmpty(), "Paper would drop it: not sent yet");
        assertEquals(1, companion.heldFrames());
        registerChannel("other:channel");
        assertTrue(sent.isEmpty(), "another channel's registration changes nothing");
        registerChannel(ProtocolLimits.CHANNEL);
        assertEquals(1, sent.size());
        assertTrue(Codec.decode(sent.getFirst(), Direction.CLIENTBOUND) instanceof Message.Welcome);
        assertEquals(0, companion.heldFrames());
        registerChannel(ProtocolLimits.CHANNEL);
        assertEquals(1, sent.size(), "delivered once");
    }

    @Test
    void aHeldFrameIsDroppedWhenThePlayerQuitsOrTheSessionEnds() {
        listening.clear();
        companion.onPluginMessageReceived(ProtocolLimits.CHANNEL, player, HELLO);
        companion.onQuit(new org.bukkit.event.player.PlayerQuitEvent(player, (net.kyori.adventure.text.Component) null,
                org.bukkit.event.player.PlayerQuitEvent.QuitReason.DISCONNECTED));
        assertEquals(0, companion.heldFrames());
        registerChannel(ProtocolLimits.CHANNEL);
        assertTrue(sent.isEmpty(), "no session, nothing sent");
    }
}
