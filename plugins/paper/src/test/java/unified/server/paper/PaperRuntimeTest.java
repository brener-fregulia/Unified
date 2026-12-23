package unified.server.paper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.papermc.paper.plugin.configuration.PluginMeta;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import org.bukkit.Server;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.messaging.Messenger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.helpers.NOPLogger;
import unified.protocol.MonotonicClock;
import unified.protocol.ProtocolLimits;
import unified.protocol.capability.ShulkerBoxSummary;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.Message;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.ConfigFile;
import unified.protocol.server.LiveConfig;

/**
 * Live configuration on Paper (SC9.1) with Bukkit fakes: enabling registers the channel at run time (announced to
 * players who join afterwards), disabling ends sessions with BYE and withdraws the channel, provider and limit changes
 * reconfigure the running endpoint, the file keeps unknown keys through Gson, and only holders of
 * {@code unified.admin.config} (default false) can change anything.
 */
class PaperRuntimeTest {
    @TempDir
    Path dir;

    private final Fakes fakes = new Fakes();
    private final Set<String> incoming = new HashSet<>();
    private final Set<String> outgoing = new HashSet<>();
    private final Map<UUID, Player> online = new HashMap<>();
    private final Map<UUID, List<Message>> received = new HashMap<>();

    private final Messenger messenger = fakes.of(Messenger.class, Map.of(
            "registerIncomingPluginChannel", a -> {
                incoming.add((String) a[1]);
                return null;
            },
            "registerOutgoingPluginChannel", a -> outgoing.add((String) a[1]),
            "unregisterIncomingPluginChannel", a -> incoming.remove((String) a[1]),
            "unregisterOutgoingPluginChannel", a -> outgoing.remove((String) a[1]),
            "isIncomingChannelRegistered", a -> incoming.contains((String) a[1]),
            "isOutgoingChannelRegistered", a -> outgoing.contains((String) a[1])));
    private final PluginManager plugins = fakes.of(PluginManager.class, Map.of());
    /** The server tick the fake reports; constant unless a test advances it. */
    private int currentTick = 100;

    /** SC9.2: the companion's once-per-tick task (deferred OFFER_CHANGED); the test runs it by hand. */
    private final List<Runnable> tickTasks = new ArrayList<>();
    private final org.bukkit.scheduler.BukkitScheduler scheduler = fakes.of(org.bukkit.scheduler.BukkitScheduler.class,
            Map.of("runTaskTimer", a -> {
                Runnable task = (Runnable) a[1];
                tickTasks.add(task);
                return fakes.of(org.bukkit.scheduler.BukkitTask.class, Map.of("cancel", b -> tickTasks.remove(task)));
            }));
    private final Server server = fakes.of(Server.class, Map.of(
            "isPrimaryThread", a -> true, "getCurrentTick", a -> currentTick, "getMessenger", a -> messenger,
            "getPluginManager", a -> plugins, "getScheduler", a -> scheduler, "getPlayer", a -> online.get((UUID) a[0]),
            "getName", a -> "Paper", "getVersion", a -> "26.3-273", "getMinecraftVersion", a -> "26.3",
            "getOnlinePlayers", a -> List.copyOf(online.values())));
    private final PluginMeta meta = fakes.of(PluginMeta.class, Map.of("getVersion", a -> "26.3.0-test"));
    private final Plugin owner = fakes.of(Plugin.class, Map.of("getServer", a -> server, "getPluginMeta", a -> meta));

    private Path file() {
        return dir.resolve("config.json");
    }

    private PaperRuntime runtime(String json) throws IOException {
        Files.writeString(file(), json);
        CompanionConfig.Loaded loaded = CompanionConfig.loadReport(file(), PaperRuntime.PARSER);
        PaperRuntime runtime = new PaperRuntime(owner, NOPLogger.NOP_LOGGER, loaded, ConfigFile.FILES,
                MonotonicClock.system());
        runtime.start();
        return runtime;
    }

    private Player join(String name) {
        UUID id = UUID.randomUUID();
        List<Message> frames = new ArrayList<>();
        received.put(id, frames);
        Player p = fakes.of(Player.class, Map.of("getUniqueId", a -> id, "getName", a -> name, "isOnline", a -> true,
                "getListeningPluginChannels", a -> Set.of(ProtocolLimits.CHANNEL), "sendPluginMessage", a -> frames.add(Codec.decode((byte[]) a[2], Direction.CLIENTBOUND))));
        online.put(id, p);
        return p;
    }

    private Player join(String name, boolean admin, boolean config) {
        UUID id = UUID.randomUUID();
        List<Message> frames = new ArrayList<>();
        received.put(id, frames);
        Player p = fakes.of(Player.class, Map.of("getUniqueId", a -> id, "getName", a -> name, "isOnline", a -> true,
                "getListeningPluginChannels", a -> Set.of(ProtocolLimits.CHANNEL),
                "sendPluginMessage", a -> frames.add(Codec.decode((byte[]) a[2], Direction.CLIENTBOUND)),
                "hasPermission", a -> PaperAdminCommand.PERMISSION.equals(a[0]) ? admin
                        : PaperAdminCommand.CONFIG_PERMISSION.equals(a[0]) && config));
        online.put(id, p);
        return p;
    }

    private void frame(PaperRuntime runtime, Player p, Message m) {
        currentTick++; // one frame per tick: the per-tick budgets never carry over between them
        runtime.companion().onPluginMessageReceived(ProtocolLimits.CHANNEL, p, Codec.encode(m, Direction.SERVERBOUND));
    }

    /** SC9.2: HELLO, then SCHEMAS declaring offer_changed and admin. */
    private void declare(PaperRuntime runtime, Player p) {
        hello(runtime, p);
        Message.Welcome welcome = (Message.Welcome) last(p);
        List<Message.SchemaSet> sets = new ArrayList<>();
        for (int i = 0; i < welcome.grants().size(); i++) {
            var grant = welcome.grants().get(i).id();
            if (grant.equals(unified.protocol.Capabilities.OFFER_CHANGED) || grant.equals(unified.protocol.Capabilities.ADMIN)) {
                sets.add(new Message.SchemaSet(i, List.of(1)));
            }
        }
        assertEquals(2, sets.size(), welcome.grants().toString());
        frame(runtime, p, new Message.Schemas(sets));
        assertEquals(welcome.sessionId(), ((Message.Welcome) last(p)).sessionId());
    }

    @Test
    void adminRequestsUseBukkitPermissionsAndTheLiveConfiguration() throws IOException {
        PaperRuntime runtime = runtime("{\"enabled\": true}");
        Player guest = join("Guest", false, false);
        Player reader = join("Reader", true, false);
        Player admin = join("Admin", true, true);
        declare(runtime, guest);
        declare(runtime, reader);
        declare(runtime, admin);
        frame(runtime, guest, new Message.AdminRequest(1, new unified.protocol.admin.AdminOp.Info()));
        Message.AdminResult guestInfo = (Message.AdminResult) last(guest);
        assertEquals(unified.protocol.admin.AdminStatus.OK, guestInfo.status());
        assertEquals("unified:paper", ((unified.protocol.admin.AdminPayload.Info) guestInfo.payload()).platform()
                .toString());
        frame(runtime, guest, new Message.AdminRequest(2, new unified.protocol.admin.AdminOp.Diagnostics(2)));
        assertEquals(unified.protocol.admin.AdminStatus.DENIED, ((Message.AdminResult) last(guest)).status());
        long revision = runtime.live().revision();
        frame(runtime, reader, new Message.AdminRequest(1, new unified.protocol.admin.AdminOp.Set(revision,
                "providers.entity_timers", new unified.protocol.admin.AdminValue.Bool(false))));
        assertEquals(unified.protocol.admin.AdminStatus.DENIED, ((Message.AdminResult) last(reader)).status());
        frame(runtime, admin, new Message.AdminRequest(1, new unified.protocol.admin.AdminOp.Set(revision,
                "providers.entity_timers", new unified.protocol.admin.AdminValue.Bool(false))));
        Message.AdminResult set = (Message.AdminResult) last(admin);
        assertEquals(unified.protocol.admin.AdminStatus.OK, set.status(), set.toString());
        assertTrue(!runtime.live().config().entityTimers());
        assertTrue(Files.readString(file()).contains("entity_timers"), "persisted");
        // Every declared session hears that the offer changed (the first one at once).
        for (Player p : List.of(guest, reader, admin)) {
            assertTrue(received.get(p.getUniqueId()).stream().anyMatch(Message.OfferChanged.class::isInstance),
                    p.getName());
        }
        assertEquals(1, tickTasks.size(), "one tick task while the companion runs");
    }

    private void hello(PaperRuntime runtime, Player p) {
        runtime.companion().onPluginMessageReceived(ProtocolLimits.CHANNEL, p,
                Codec.encode(new Message.Hello(1, 1), Direction.SERVERBOUND));
    }

    private Message last(Player p) {
        return received.get(p.getUniqueId()).getLast();
    }

    @Test
    void enablingLiveRegistersTheChannelAndDisablingEndsSessionsWithBye() throws IOException {
        PaperRuntime runtime = runtime("{\"enabled\": false}");
        assertNull(runtime.companion());
        assertTrue(incoming.isEmpty(), "disabled: the channel is not announced");

        LiveConfig.Outcome enable = runtime.live().set(LiveConfig.Actor.console(), "enabled", "true");
        assertEquals(LiveConfig.Status.OK, enable.status(), enable.lines().toString());
        assertNotNull(runtime.companion());
        assertEquals(Set.of(ProtocolLimits.CHANNEL), incoming, "registered now; Paper announces it at join");
        assertEquals(Set.of(ProtocolLimits.CHANNEL), outgoing);
        assertTrue(enable.lines().stream().anyMatch(l -> l.contains("Connected players must reconnect")));

        Player alex = join("Alex");
        hello(runtime, alex);
        assertInstanceOf(Message.Welcome.class, last(alex));
        assertEquals(1, runtime.companion().endpoint().sessionCount());

        assertEquals(LiveConfig.Status.OK, runtime.live().set(LiveConfig.Actor.console(), "enabled", "false").status());
        assertInstanceOf(Message.Bye.class, last(alex), "the session ends with a BYE");
        assertNull(runtime.companion());
        assertTrue(incoming.isEmpty() && outgoing.isEmpty(), "channel withdrawn");
        assertFalse(CompanionConfig.parseStrict(PaperRuntime.PARSER.apply(Files.readString(file()))).config()
                .enabled());
    }

    @Test
    void providerAndLimitChangesReconfigureTheRunningEndpoint() throws IOException {
        PaperRuntime runtime = runtime("""
                {"enabled": true, "providers": {"shulker_summary": false, "claims": {"radius": 16}},
                 "limits": {"requests_per_second": 4}, "owner_note": "do not touch"}
                """);
        PaperCompanion companion = runtime.companion();
        Player alex = join("Alex");
        hello(runtime, alex);
        assertTrue(runtime.live().set(LiveConfig.Actor.console(), "providers.shulker_summary", "true").success());
        assertTrue(runtime.live().set(LiveConfig.Actor.console(), "limits.requests_per_second", "2").success());
        assertEquals(companion, runtime.companion(), "same companion; sessions kept");
        assertEquals(1, companion.endpoint().sessionCount());
        assertTrue(companion.endpoint().offer().enabled().contains(ShulkerBoxSummary.GRANT));
        assertEquals(2, companion.endpoint().offer().limits().requestsPerSecond());
        String text = Files.readString(file());
        assertTrue(text.contains("\"radius\": 16") && text.contains("\"owner_note\": \"do not touch\""), text);
        assertEquals(3, runtime.live().revision());
    }

    @Test
    void theConsoleAlwaysMayChangeTheConfigurationAsBukkitDeniesDefaultFalseToIt() throws Exception {
        PaperRuntime runtime = runtime("{}");
        PaperAdminCommand command = new PaperAdminCommand(new PaperDiagnostics(owner, () -> runtime.live().loaded(),
                runtime::companion, runtime::live));
        List<String> lines = new ArrayList<>();
        // As on a real Paper server (AT3.1): the console holds unified.admin (default op) but hasPermission is false
        // for unified.admin.config (default false), with or without a permission plugin.
        CommandSender console = sender(ConsoleCommandSender.class, Set.of(PaperAdminCommand.PERMISSION), lines);
        command.run(console, new String[] {"config", "set", "providers.shulker_summary", "true"});
        assertTrue(runtime.live().config().shulkerSummary(), lines.toString());
        assertEquals("Config updated (revision 2)", lines.getFirst());
        assertEquals(List.of("get", "set"), List.copyOf(command.suggest(console, new String[] {"config", ""})));
        lines.clear();
        command.run(console, new String[] {"reload"});
        assertEquals("Reloaded config (revision 2)", lines.getFirst());
    }

    @Test
    void changingNeedsTheConfigurationPermissionWhichNoOneHasByDefault() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/paper-plugin.yml")) {
            String yml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(yml.contains("  unified.admin.config:\n"), yml);
            assertTrue(yml.substring(yml.indexOf("unified.admin.config:")).contains("    default: false\n"), yml);
        }
        PaperRuntime runtime = runtime("{}");
        PaperAdminCommand command = new PaperAdminCommand(new PaperDiagnostics(owner, () -> runtime.live().loaded(),
                runtime::companion, runtime::live));

        List<String> lines = new ArrayList<>();
        CommandSender operator = sender(Player.class, Set.of(PaperAdminCommand.PERMISSION), lines);
        command.run(operator, new String[] {"config", "set", "providers.shulker_summary", "true"});
        assertTrue(lines.getFirst().contains("configuration permission"), lines.toString());
        assertFalse(runtime.live().config().shulkerSummary());
        assertEquals(List.of("get"), List.copyOf(command.suggest(operator, new String[] {"config", ""})));
        lines.clear();
        command.run(operator, new String[] {"config", "get", "limits.burst"});
        assertEquals(List.of("limits.burst", "  Current: 8", "  Type: integer",
                "  Default: 8", "  Accepted: 1 to 64"), lines);

        lines.clear();
        command.run(operator, new String[] {"config"});
        assertEquals("Unified Server config (revision 1)", lines.getFirst());
        assertEquals(List.of("General", "Providers", "Limits", "Diagnostics", "Updates"),
                List.of(lines.get(1), lines.get(3), lines.get(11), lines.get(18), lines.get(20)));
        // SA4.1 added limits.shulker_access_tick_micros to the Limits section (two lines: it continues on a second).
        // SA3 added providers.shulker_access to the Providers section (one more line).
        assertEquals(22, lines.size());
        assertTrue(lines.stream().allMatch(line -> line.length() <= 56 && !line.contains("§")), lines::toString);

        lines.clear();
        CommandSender owner = sender(Player.class, Set.of(PaperAdminCommand.PERMISSION,
                PaperAdminCommand.CONFIG_PERMISSION), lines);
        command.run(owner, new String[] {"config", "set", "providers.shulker_summary", "true"});
        assertTrue(runtime.live().config().shulkerSummary(), lines.toString());
        assertEquals(List.of("Config updated (revision 2)", "providers.shulker_summary: false -> true",
                "Reconnect to use newly enabled providers."), lines.subList(0, 3));
        assertEquals(List.of("get", "set"), List.copyOf(command.suggest(owner, new String[] {"config", ""})));

        lines.clear();
        CommandSender console = sender(ConsoleCommandSender.class, Set.of(PaperAdminCommand.PERMISSION,
                PaperAdminCommand.CONFIG_PERMISSION), lines);
        command.run(console, new String[] {"reload"});
        assertEquals(List.of("Reloaded config (revision 2)", "No changes"), lines);

        Files.writeString(file(), "{\"limits\": {\"burst\": 12}}");
        lines.clear();
        command.run(console, new String[] {"reload"});
        assertEquals(List.of("Reloaded config (revision 3)", "providers.shulker_summary: true -> false",
                "limits.burst: 8 -> 12", "Disabled providers answer UNSUPPORTED on the next query.",
                "Player limits apply to all sessions now.", "Connected clients keep their negotiated pacing.",
                "Requests above the new limits receive BUSY."), lines);

        Files.writeString(file(), "{\"limits\": {\"burst\": 99}}");
        lines.clear();
        command.run(console, new String[] {"reload"});
        assertEquals("Configuration reload failed", lines.getFirst());
        assertTrue(lines.stream().anyMatch(line -> line.contains("burst must be between 1 and 64")), lines::toString);
        assertEquals(3, runtime.live().revision());
    }

    private <T extends CommandSender> T sender(Class<T> type, Set<String> permissions, List<String> lines) {
        UUID id = UUID.randomUUID();
        Map<String, Function<Object[], Object>> answers = new HashMap<>();
        answers.put("hasPermission", a -> permissions.contains((String) a[0]));
        answers.put("getServer", a -> server);
        answers.put("getName", a -> "Steve");
        answers.put("getUniqueId", a -> id);
        answers.put("getOnlinePlayers", a -> List.of());
        answers.put("sendMessage", a -> {
            lines.add(((TextComponent) (Component) a[0]).content());
            return null;
        });
        return fakes.of(type, answers);
    }
}
