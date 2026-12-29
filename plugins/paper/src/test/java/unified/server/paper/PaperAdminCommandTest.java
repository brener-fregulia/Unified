package unified.server.paper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.papermc.paper.plugin.configuration.PluginMeta;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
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
import org.bukkit.plugin.messaging.Messenger;
import org.junit.jupiter.api.Test;
import org.slf4j.helpers.NOPLogger;
import unified.protocol.MonotonicClock;
import unified.protocol.ProtocolLimits;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.Message;
import unified.protocol.server.CompanionConfig;

/**
 * {@code /unified} on Paper (SC7) with Bukkit fakes: the permission and its operator default, console execution,
 * disabled configuration, missing and negotiated sessions, a failing channel check, the live counters and completion.
 */
class PaperAdminCommandTest {
    private static final Path FILE = Path.of("plugins", "UnifiedServer", "config.json");

    private final Fakes fakes = new Fakes();
    private final UUID alexId = UUID.randomUUID();
    private final Set<String> incoming = new java.util.HashSet<>(Set.of(ProtocolLimits.CHANNEL));
    private final Set<String> outgoing = new java.util.HashSet<>(Set.of(ProtocolLimits.CHANNEL));
    private final Map<String, Player> online = new HashMap<>();

    private final Messenger messenger = fakes.of(Messenger.class, Map.of(
            "isIncomingChannelRegistered", a -> incoming.contains((String) a[1]),
            "isOutgoingChannelRegistered", a -> outgoing.contains((String) a[1])));
    private final Server server = fakes.of(Server.class, Map.of(
            "isPrimaryThread", a -> true, "getCurrentTick", a -> 100,
            "getName", a -> "Paper", "getVersion", a -> "26.3-273-abcdef (MC: 26.3)",
            "getMinecraftVersion", a -> "26.3", "getMessenger", a -> messenger,
            "getPlayerExact", a -> online.get(((String) a[0]).toLowerCase(java.util.Locale.ROOT)),
            "getOnlinePlayers", a -> List.copyOf(online.values())));
    private final PluginMeta meta = fakes.of(PluginMeta.class, Map.of("getVersion", a -> "26.3.0-test"));
    private final Plugin owner = fakes.of(Plugin.class, Map.of("getServer", a -> server, "getPluginMeta", a -> meta));

    private CompanionConfig.Loaded config = loaded(CompanionConfig.defaults());
    private PaperCompanion companion = new PaperCompanion(owner, CompanionConfig.defaults(), NOPLogger.NOP_LOGGER,
            MonotonicClock.system());
    private final PaperAdminCommand command = new PaperAdminCommand(
            new PaperDiagnostics(owner, () -> config, () -> companion));

    private static CompanionConfig.Loaded loaded(CompanionConfig c) {
        return new CompanionConfig.Loaded(FILE, c, CompanionConfig.Origin.FILE, List.of());
    }

    private Player player(String name, UUID id, Set<String> channels) {
        Map<String, Function<Object[], Object>> answers = new HashMap<>();
        answers.put("getUniqueId", a -> id);
        answers.put("getName", a -> name);
        answers.put("isOnline", a -> true);
        answers.put("getListeningPluginChannels", a -> channels);
        answers.put("sendPluginMessage", a -> null);
        Player p = fakes.of(Player.class, answers);
        online.put(name.toLowerCase(java.util.Locale.ROOT), p);
        return p;
    }

    /** A sender recording every line; {@code console} senders are {@link ConsoleCommandSender}s with every permission. */
    private <T extends CommandSender> T sender(Class<T> type, boolean permitted, List<String> lines) {
        return fakes.of(type, Map.of(
                "hasPermission", a -> permitted,
                "getServer", a -> server,
                "sendMessage", a -> {
                    lines.add(((TextComponent) (Component) a[0]).content());
                    return null;
                }));
    }

    private List<String> runAsConsole(String... args) {
        List<String> lines = new ArrayList<>();
        command.run(sender(ConsoleCommandSender.class, true, lines), args);
        return lines;
    }

    private static boolean has(List<String> lines, String text) {
        return lines.stream().anyMatch(l -> l.contains(text));
    }

    @Test
    void requiresTheAdminPermissionWhichDefaultsToOperators() throws Exception {
        assertEquals("unified.admin", command.permission());
        assertFalse(command.canUse(sender(Player.class, false, new ArrayList<>())), "a non-operator player");
        assertTrue(command.canUse(sender(Player.class, true, new ArrayList<>())), "a player granted unified.admin");
        assertTrue(command.canUse(sender(ConsoleCommandSender.class, true, new ArrayList<>())), "the console");
        try (InputStream in = getClass().getResourceAsStream("/paper-plugin.yml")) {
            String yml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(yml.contains("permissions:\n  unified.admin:\n"), yml);
            assertTrue(yml.contains("    default: op\n"), yml);
        }
    }

    private static final String SPAWNER =
            TrialSpawnerTimer.AVAILABLE ? "unified:trial_spawner_cooldown (schema 1), " : "";

    @Test
    void theTrialSpawnerTimerExistsExactlySincePaper1214() {
        assertEquals(!Set.of("1.21", "1.21.1", "1.21.3").contains(System.getProperty("unified.test.minecraft")),
                TrialSpawnerTimer.AVAILABLE);
        assertEquals(TrialSpawnerTimer.AVAILABLE,
                PaperCompanion.available(CompanionConfig.defaults()).trialSpawnerCooldown());
    }

    @Test
    void consoleStatusReportsTheRuntime() {
        List<String> lines = runAsConsole("status");
        assertEquals("Unified Server Paper 26.3.0-test", lines.getFirst());
        assertTrue(has(lines, "Platform: Paper 26.3-273-abcdef (MC: 26.3); Minecraft 26.3"), lines::toString);
        assertTrue(has(lines, "Companion: enabled and running"), lines::toString);
        assertTrue(has(lines, "Channel unified:companion: incoming registered, outgoing registered"),
                lines::toString);
        // The file switches the provider on; a Paper API without the timer still never offers it.
        assertTrue(has(lines, "Capabilities: " + SPAWNER + "unified:entity_owner (schema 1)"), lines::toString);
    }

    @Test
    void noArgumentsShowsHelpWithTheRegisteredLabel() {
        assertEquals("/unified status - version, platform, protocol, channel, capabilities, sessions and limits",
                runAsConsole().get(2));
        command.label(PaperAdminCommand.NAMESPACED);
        assertTrue(runAsConsole("help").get(1).startsWith("/unifiedserver:unified help"));
    }

    @Test
    void validatePassesLocallyAndFailsAMissingChannel() {
        List<String> healthy = runAsConsole("validate");
        assertTrue(has(healthy, TrialSpawnerTimer.AVAILABLE ? "Summary: 8 PASS, 0 WARN, 0 FAIL"
                : "Summary: 7 PASS, 1 WARN, 0 FAIL"), healthy::toString);
        assertTrue(has(healthy, TrialSpawnerTimer.AVAILABLE
                ? "[PASS] Provider trial_spawner_cooldown: Paper trial spawner API present"
                : "[WARN] Provider trial_spawner_cooldown: not offered: "), healthy::toString);
        assertTrue(has(healthy, "[PASS] Runtime dependency Gson"), healthy::toString);
        assertTrue(has(healthy, "no client connection was tested"), healthy::toString);

        outgoing.clear();
        List<String> broken = runAsConsole("validate");
        assertTrue(has(broken, "[FAIL] Outgoing channel: unified:companion not registered"), broken::toString);
        assertTrue(has(broken, "1 FAIL"), broken::toString);
    }

    @Test
    void disabledConfiguration() {
        config = loaded(new CompanionConfig(false, true, false, 4, 8, 64, 500, false));
        companion = null;
        incoming.clear();
        outgoing.clear();
        player("Alex", alexId, Set.of(ProtocolLimits.CHANNEL));
        assertTrue(has(runAsConsole("status"), "Companion: disabled by config.json"));
        assertTrue(has(runAsConsole("validate"), "[WARN] Companion: disabled by config.json"));
        assertEquals(List.of("Unified Server Paper: no statistics (companion disabled)"), runAsConsole("stats"));
        assertTrue(runAsConsole("player", "Alex").getFirst().contains("no Unified session (companion disabled)"));
    }

    @Test
    void playerSessionsAndLiveCounters() {
        Player alex = player("Alex", alexId, Set.of(ProtocolLimits.CHANNEL));
        player("Steve", UUID.randomUUID(), Set.of());
        assertTrue(runAsConsole("player", "alex").getFirst().contains("pending or unknown"));
        assertTrue(runAsConsole("player", "Steve").getFirst().contains("no Unified session"));
        assertEquals(List.of("No online player named Nobody"), runAsConsole("player", "Nobody"));

        companion.onPluginMessageReceived(ProtocolLimits.CHANNEL, alex,
                Codec.encode(new Message.Hello(1, 1), Direction.SERVERBOUND));
        assertEquals(List.of("Alex: negotiated Unified session", "Protocol: 1",
                "Granted capabilities: " + SPAWNER + "unified:entity_owner (schema 1), unified:block_progress (schema 1), unified:entity_timers (schema 1)",
                "Shulker Access now: unavailable, the provider is off (providers.shulker_access)",
                "Client channel: announced unified:companion"), runAsConsole("player", "Alex"));

        companion.onPluginMessageReceived(ProtocolLimits.CHANNEL, alex, new byte[] {0x55, 0x01});
        List<String> stats = runAsConsole("stats");
        assertTrue(has(stats, "Active sessions: 1"), stats::toString);
        assertTrue(has(stats, "malformed: 1"), stats::toString);
        assertTrue(has(runAsConsole("status"), "Active sessions: 1"));
    }

    @Test
    void completesSubcommandsAndVisiblePlayers() {
        player("Alex", alexId, Set.of());
        CommandSender console = sender(ConsoleCommandSender.class, true, new ArrayList<>());
        assertEquals(List.of("status", "stats"), List.copyOf(command.suggest(console, new String[] {"st"})));
        assertEquals(List.of("Alex"), List.copyOf(command.suggest(console, new String[] {"player", "a"})));
        assertEquals(List.of(), List.copyOf(command.suggest(console, new String[] {"stats", ""})));
    }
}
