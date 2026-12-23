package unified.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.Message;
import unified.protocol.server.AdminCommand;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.CompanionDiagnostics;
import unified.protocol.server.CompanionDiagnostics.Check;
import unified.protocol.server.CompanionDiagnostics.OnlinePlayer;
import unified.protocol.server.CompanionDiagnostics.Result;
import unified.protocol.server.CompanionEndpoint;
import unified.protocol.server.ConfigFile;
import unified.protocol.server.LiveConfig;
import unified.protocol.server.RateLimitedLog;
import unified.protocol.server.TargetChecks;

/**
 * The shared administrative reports (SC7) over a real {@link CompanionEndpoint} driven with real frames: status,
 * validate, stats and player for enabled, disabled, failing and unreadable configurations, and the command parsing
 * both adapters delegate to.
 */
class DiagnosticsTest {
    private static final Path FILE = Path.of("config", "unified-server.json");
    private final FakeClock clock = new FakeClock();
    private final List<byte[]> sent = new ArrayList<>();

    private final CompanionEndpoint.Platform<UUID> platform = new CompanionEndpoint.Platform<>() {
        @Override
        public UUID id(UUID p) {
            return p;
        }

        @Override
        public String name(UUID p) {
            return "Alex";
        }

        @Override
        public TargetChecks checks(UUID p) {
            return new PipelineTest.Checks();
        }

        @Override
        public void send(UUID p, byte[] frame) {
            sent.add(frame);
        }
    };

    /** A test source whose every answer can be changed per test. */
    final class Source implements CompanionDiagnostics.Source {
        CompanionConfig.Loaded loaded;
        CompanionEndpoint<UUID> endpoint;
        LiveConfig live;
        boolean incoming = true, outgoing = true;
        List<Check> platformChecks = List.of(Check.pass("Provider trial_spawner_cooldown", "accessor applied"));
        final Map<String, OnlinePlayer> online = new java.util.HashMap<>();

        Source(CompanionConfig config) {
            loaded = new CompanionConfig.Loaded(FILE, config, CompanionConfig.Origin.FILE, List.of());
            endpoint = config.enabled() ? new CompanionEndpoint<>(config, clock, new RateLimitedLog(
                    new RateLimitedLog.Sink() {
                        @Override
                        public void warn(String line) {
                        }

                        @Override
                        public void info(String line) {
                        }
                    }, false, clock), platform) : null;
        }

        @Override
        public String companionName() {
            return "Unified Server Test";
        }

        @Override
        public String companionVersion() {
            return "26.3.0-test";
        }

        @Override
        public String platform() {
            return "Test server";
        }

        @Override
        public String minecraftVersion() {
            return "26.3";
        }

        @Override
        public CompanionConfig.Loaded config() {
            return live != null ? live.loaded() : loaded;
        }

        @Override
        public LiveConfig liveConfig() {
            return live;
        }

        @Override
        public CompanionEndpoint<?> endpoint() {
            return endpoint;
        }

        @Override
        public boolean incomingChannelRegistered() {
            return incoming;
        }

        @Override
        public boolean outgoingChannelRegistered() {
            return outgoing;
        }

        @Override
        public List<Check> platformChecks() {
            return platformChecks;
        }

        @Override
        public OnlinePlayer player(String name) {
            return online.get(name.toLowerCase(java.util.Locale.ROOT));
        }

        OnlinePlayer join(String name, boolean announced) {
            OnlinePlayer p = new OnlinePlayer(name, UUID.randomUUID(), announced);
            online.put(name.toLowerCase(java.util.Locale.ROOT), p);
            return p;
        }
    }

    private void frame(Source s, UUID player, Message message, long tick) {
        s.endpoint.receive(player, Codec.encode(message, Direction.SERVERBOUND), tick);
    }

    private static boolean has(List<String> lines, String text) {
        return lines.stream().anyMatch(l -> l.contains(text));
    }

    @Test
    void statusReportsTheRunningState() {
        Source s = new Source(CompanionConfig.defaults());
        OnlinePlayer alex = s.join("Alex", true);
        frame(s, alex.id(), new Message.Hello(1, 1), 0);
        List<String> status = CompanionDiagnostics.status(s);
        assertEquals("Unified Server Test 26.3.0-test", status.getFirst());
        assertTrue(has(status, "Platform: Test server; Minecraft 26.3"), status::toString);
        assertTrue(has(status, "Companion: enabled and running"), status::toString);
        assertTrue(has(status, "Protocol versions: 1"), status::toString);
        assertTrue(has(status, "Updates: not checked (updates.check is off)"), status::toString);
        assertTrue(has(status, "Channel unified:companion: incoming registered, outgoing registered"),
                status::toString);
        assertTrue(has(status, "Capabilities: unified:trial_spawner_cooldown (schema 1)"), status::toString);
        assertTrue(has(status, "Active sessions: 1"), status::toString);
        assertTrue(has(status, "Request limits: 4/s per player (burst 8), 64 per tick, 500 µs per tick"),
                status::toString);
    }

    @Test
    void statusOfADisabledCompanionClaimsNothing() {
        Source s = new Source(new CompanionConfig(false, true, false, 4, 8, 64, 500, false));
        s.incoming = false;
        s.outgoing = false;
        List<String> status = CompanionDiagnostics.status(s);
        assertTrue(has(status, "Companion: disabled by unified-server.json"), status::toString);
        assertTrue(has(status, "incoming not registered, outgoing not registered"), status::toString);
        assertTrue(has(status, "Capabilities: none advertised"), status::toString);
        assertTrue(has(status, "Active sessions: 0"), status::toString);
    }

    @Test
    void validatePassesAHealthyCompanionButNeverClaimsAClientConnection() {
        Source s = new Source(CompanionConfig.defaults());
        List<Check> checks = CompanionDiagnostics.checks(s);
        assertTrue(checks.stream().allMatch(c -> c.result() == Result.PASS), checks::toString);
        assertEquals(List.of("Configuration", "Companion endpoint", "Protocol", "Incoming channel",
                "Outgoing channel", "Shulker summary", "Provider trial_spawner_cooldown"), checks.stream().map(Check::name).toList());
        List<String> lines = CompanionDiagnostics.validate(s, "unified");
        assertTrue(has(lines, "Summary: 7 PASS, 0 WARN, 0 FAIL"), lines::toString);
        assertTrue(has(lines, "no client connection was tested"), lines::toString);
        assertTrue(sent.isEmpty(), "validation sends nothing");
        assertEquals(0, s.endpoint.sessionCount(), "the protocol self-test opens no session");
        assertEquals(new CompanionEndpoint.Stats(0, 0, 0, 0, 0, 0, 0, 0), s.endpoint.stats(),
                "validation changes no counter");
    }

    @Test
    void validateReportsEachFailure() {
        Source s = new Source(CompanionConfig.defaults());
        s.outgoing = false;
        s.platformChecks = List.of(Check.fail("Provider trial_spawner_cooldown", "accessor missing"));
        List<Check> checks = CompanionDiagnostics.checks(s);
        assertEquals(Result.FAIL, find(checks, "Outgoing channel").result());
        assertEquals(Result.PASS, find(checks, "Incoming channel").result());
        assertEquals(Result.FAIL, find(checks, "Provider trial_spawner_cooldown").result());
        assertTrue(has(CompanionDiagnostics.validate(s, "unified"), "Summary: 5 PASS, 0 WARN, 2 FAIL"));
        assertFalse(AdminCommand.run(s, "unified", "validate").success(), "a FAIL makes the command fail");

        s.endpoint = null;
        assertEquals(Result.FAIL, find(CompanionDiagnostics.checks(s), "Companion endpoint").result(),
                "enabled but not running");
    }

    @Test
    void validateOfADisabledCompanionWarnsAndStops() {
        Source s = new Source(new CompanionConfig(false, true, false, 4, 8, 64, 500, false));
        List<Check> checks = CompanionDiagnostics.checks(s);
        assertEquals(2, checks.size(), checks::toString);
        assertEquals(Result.WARN, find(checks, "Companion").result());
        assertTrue(AdminCommand.run(s, "unified", "validate").success());
    }

    @Test
    void shulkerSummaryStateIsReportedAndNoticedOnlyWhenOn() {
        Source off = new Source(CompanionConfig.defaults());
        assertTrue(has(CompanionDiagnostics.status(off),
                "Providers: trial_spawner_cooldown on, shulker_summary off (default; opt-in)"));
        assertEquals("off (default; opt-in)", find(CompanionDiagnostics.checks(off), "Shulker summary").detail());
        assertEquals(null, CompanionDiagnostics.shulkerNotice("X", CompanionConfig.defaults()));
        CompanionConfig on = CompanionConfig.defaults().withShulkerSummary(true);
        Source opted = new Source(on);
        assertTrue(has(CompanionDiagnostics.status(opted), "shulker_summary on (opt-in; third-party protection not "
                + "checked)"));
        assertTrue(CompanionDiagnostics.shulkerNotice("X", on).contains("NOT checked"));
        assertTrue(CompanionDiagnostics.startupLine("X", "1", new CompanionConfig.Loaded(java.nio.file.Path.of("f"),
                on, CompanionConfig.Origin.FILE, List.of())).contains("unified:shulker_summary (schema 1)"));
    }

    @Test
    void validateWarnsWhenEveryProviderIsOff() {
        Source s = new Source(new CompanionConfig(true, false, false, 4, 8, 64, 500, false, false, false, false, false));
        assertEquals(Result.WARN, find(CompanionDiagnostics.checks(s), "Capabilities").result());
    }

    @Test
    void configurationOriginsAreReported(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("unified-server.json");
        CompanionConfig.Loaded created = CompanionConfig.loadReport(file, json -> Map.of());
        assertEquals(CompanionConfig.Origin.CREATED, created.origin());
        assertTrue(Files.exists(file));

        CompanionConfig.Loaded clamped = CompanionConfig.loadReport(file,
                json -> Map.of("limits", Map.of("burst", 1000.0)));
        assertEquals(CompanionConfig.Origin.FILE, clamped.origin());
        assertEquals(1, clamped.warnings().size());

        CompanionConfig.Loaded broken = CompanionConfig.loadReport(file, json -> {
            throw new IllegalStateException("broken JSON");
        });
        assertEquals(CompanionConfig.Origin.UNREADABLE, broken.origin());
        assertEquals(CompanionConfig.defaults(), broken.config());

        Source s = new Source(CompanionConfig.defaults());
        s.loaded = created;
        assertEquals(Result.PASS, find(CompanionDiagnostics.checks(s), "Configuration").result());
        s.loaded = clamped;
        assertEquals(Result.WARN, find(CompanionDiagnostics.checks(s), "Configuration").result());
        s.loaded = broken;
        assertEquals(Result.FAIL, find(CompanionDiagnostics.checks(s), "Configuration").result());
    }

    @Test
    void statsAreTheEndpointsOwnCounters() {
        Source s = new Source(CompanionConfig.defaults());
        OnlinePlayer alex = s.join("Alex", true);
        UUID vanilla = UUID.randomUUID();
        frame(s, vanilla, new Message.Hello(1, 1), 0); // a HELLO from anyone negotiates
        s.endpoint.receive(alex.id(), new byte[] {0x55}, 0); // no session: ignored
        frame(s, alex.id(), new Message.Hello(1, 1), 0);
        frame(s, alex.id(), new Message.Query(1, NamespacedId.parse("minecraft:overworld"),
                new Target.Block(1, 1, 1, NamespacedId.parse("minecraft:trial_spawner")),
                List.of(new unified.protocol.message.CapabilityQuery(0, Revision.NONE))), 0);
        CompanionEndpoint.Stats stats = s.endpoint.stats();
        List<String> lines = CompanionDiagnostics.stats(s);
        assertTrue(has(lines, "Active sessions: 2 (HELLO throttle entries: 2)"), lines::toString);
        assertTrue(has(lines, "Queries: " + stats.queries() + ", answers: " + stats.answered() + ", busy responses: "
                + stats.busy()), lines::toString);
        assertEquals(1, stats.queries());
        assertTrue(has(lines, "Frames dropped: " + stats.dropped() + ", ignored: " + stats.ignored() + ", malformed: "
                + stats.malformed()), lines::toString);
        assertEquals(1, stats.ignored());
        assertTrue(has(lines, "Last query outcome: "), lines::toString);

        Source disabled = new Source(new CompanionConfig(false, true, false, 4, 8, 64, 500, false));
        assertEquals(List.of("Unified Server Test: no statistics (companion disabled)"),
                CompanionDiagnostics.stats(disabled));
    }

    @Test
    void playerDistinguishesEveryEvidencedState() {
        Source s = new Source(CompanionConfig.defaults());
        OnlinePlayer negotiated = s.join("Alex", true);
        OnlinePlayer refused = s.join("Old", true);
        OnlinePlayer pending = s.join("Joining", true);
        OnlinePlayer vanilla = s.join("Steve", false);
        frame(s, negotiated.id(), new Message.Hello(1, 1), 0);
        frame(s, refused.id(), new Message.Hello(2, 3), 0);

        List<String> alex = CompanionDiagnostics.player(s, "alex");
        assertEquals("Alex: negotiated Unified session", alex.get(0));
        assertEquals("Protocol: 1", alex.get(1));
        assertEquals("Granted capabilities: unified:trial_spawner_cooldown (schema 1), unified:entity_owner (schema 1), "
                + "unified:block_progress (schema 1), unified:entity_timers (schema 1)", alex.get(2));
        assertFalse(alex.stream().anyMatch(l -> l.contains(negotiated.id().toString())), "no UUID shown");

        assertTrue(CompanionDiagnostics.player(s, "Old").getFirst().contains("no active session, but a HELLO"));
        assertTrue(CompanionDiagnostics.player(s, "Joining").getFirst().contains("pending or unknown"));
        assertTrue(CompanionDiagnostics.player(s, "Steve").getFirst().contains("no Unified session"));
        assertEquals(List.of("No online player named Nobody"), CompanionDiagnostics.player(s, "Nobody"));

        s.endpoint.disconnect(negotiated.id());
        assertTrue(CompanionDiagnostics.player(s, "Alex").getFirst().contains("pending or unknown"),
                "a rejoined player starts over");

        Source disabled = new Source(new CompanionConfig(false, true, false, 4, 8, 64, 500, false));
        disabled.join("Alex", true);
        assertTrue(CompanionDiagnostics.player(disabled, "Alex").getFirst().contains("companion disabled"));
        assertTrue(vanilla != null);
    }

    @Test
    void commandParsingAndHelp() {
        Source s = new Source(CompanionConfig.defaults());
        s.join("Alex", false);
        assertEquals(AdminCommand.help("unified"), AdminCommand.run(s, "unified").lines());
        assertEquals(AdminCommand.help("unifiedserver:unified"),
                AdminCommand.run(s, "unifiedserver:unified", "HELP").lines());
        assertTrue(AdminCommand.run(s, "unified", "status").success());
        assertTrue(AdminCommand.run(s, "unified", "stats").success());
        assertTrue(AdminCommand.run(s, "unified", "player", "Alex").success());
        assertFalse(AdminCommand.run(s, "unified", "player", "Nobody").success());
        assertEquals(List.of("Usage: /unified player <name>"), AdminCommand.run(s, "unified", "player").lines());
        assertEquals(List.of("Usage: /unified status"), AdminCommand.run(s, "unified", "status", "x").lines());
        AdminCommand.Reply unknown = AdminCommand.run(s, "unified", "restart");
        assertFalse(unknown.success());
        assertEquals(List.of("Unknown subcommand restart; see /unified help"), unknown.lines());
        // SC9.1: without a live configuration (this source has none), config and reload say so and change nothing.
        assertEquals(List.of("Live configuration is not available on this server"),
                AdminCommand.run(s, "unified", "config").lines());
        assertFalse(AdminCommand.run(s, "unified", "reload").success());
    }

    @Test
    void suggestions() {
        List<String> online = List.of("Alex", "alice", "Steve");
        List<String> readOnly = AdminCommand.SUBCOMMANDS.stream().filter(c -> !c.equals("reload")).toList();
        assertEquals(readOnly, AdminCommand.suggest(online));
        assertEquals(readOnly, AdminCommand.suggest(online, ""));
        assertEquals(AdminCommand.SUBCOMMANDS, AdminCommand.suggest(online, true, ""));
        assertEquals(List.of("status", "stats"), AdminCommand.suggest(online, "st"));
        assertEquals(List.of("Alex", "alice"), AdminCommand.suggest(online, "player", "al"));
        assertEquals(List.of(), AdminCommand.suggest(online, "status", ""));
        assertEquals(List.of(), AdminCommand.suggest(online, "player", "Alex", ""));
    }

    @Test
    void startupLineNamesVersionStateProtocolChannelAndCapabilities() {
        CompanionConfig.Loaded on = new CompanionConfig.Loaded(FILE, CompanionConfig.defaults(),
                CompanionConfig.Origin.FILE, List.of());
        assertEquals("Unified Server Test 1.0 enabled: protocol 1, channel unified:companion, capabilities "
                + "unified:trial_spawner_cooldown (schema 1), unified:entity_owner (schema 1), unified:block_progress (schema 1), "
                + "unified:entity_timers (schema 1)", CompanionDiagnostics.startupLine("Unified Server Test",
                        "1.0", on));
        CompanionConfig.Loaded off = new CompanionConfig.Loaded(FILE,
                new CompanionConfig(false, true, false, 4, 8, 64, 500, false), CompanionConfig.Origin.CREATED, List.of());
        assertEquals("Unified Server Test 1.0 disabled by unified-server.json: no channel registered, no capability "
                + "advertised; default unified-server.json written", CompanionDiagnostics.startupLine(
                        "Unified Server Test", "1.0", off));
    }

    private static Check find(List<Check> checks, String name) {
        return checks.stream().filter(c -> c.name().equals(name)).findFirst().orElseThrow(
                () -> new AssertionError(name + " missing from " + checks));
    }

    @Test
    void configCommandsReadForAdminsAndChangeOnlyWithThePermission(@org.junit.jupiter.api.io.TempDir Path dir)
            throws java.io.IOException {
        Source s = new Source(CompanionConfig.defaults());
        Path file = dir.resolve("unified-server.json");
        java.nio.file.Files.writeString(file, CompanionConfig.defaults().toJson());
        List<String> audit = new ArrayList<>();
        s.live = new LiveConfig(s.loaded, new ConfigFile(file, LiveConfigTest.TestJson::parse, ConfigFile.FILES),
                (previous, next) -> s.endpoint.reconfigure(next), new LiveConfig.Log() {
                    @Override
                    public void info(String line) {
                        audit.add(line);
                    }

                    @Override
                    public void warn(String line) {
                        audit.add(line);
                    }
                });
        AdminCommand.Caller steve = AdminCommand.Caller.readOnly(LiveConfig.Actor.player("Steve", UUID.randomUUID()));

        AdminCommand.Reply listing = AdminCommand.run(s, steve, "unified", "config");
        assertTrue(listing.success());
        assertEquals(List.of("Unified Server config (revision 1)", "General",
                "  enabled = true | boolean | default true", "Providers",
                "  trial_spawner_cooldown = true | boolean | default true",
                "  shulker_summary = false | boolean | default false",
                "  entity_owner = true | boolean | default true",
                "  entity_owner_names = true | boolean | default true",
                "  block_progress = true | boolean | default true",
                "  entity_timers = true | boolean | default true",
                "  shulker_access = false | boolean | default false", "Limits",
                "  requests_per_second = 4 | integer | default 4", "  burst = 8 | integer | default 8",
                "  requests_per_tick = 64 | integer | default 64", "  max_tick_micros = 500 | integer | default 500",
                "  shulker_access_tick_micros = 1500", "      integer | default 1500",
                "Diagnostics", "  log_rejections = false | boolean | default false",
                "Updates", "  check = false | boolean | default false"), listing.lines());
        assertEquals(Set.of(0, 1, 3, 11, 18, 20), listing.headings());
        assertTrue(listing.lines().stream().allMatch(line -> line.length() <= 56), listing.lines().toString());
        assertEquals(List.of("enabled", "  Current: true", "  Type: boolean", "  Default: true",
                "  Accepted: true or false"), AdminCommand.run(s, steve, "unified", "config", "get", "enabled").lines());
        assertEquals(List.of("limits.burst", "  Current: 8", "  Type: integer",
                "  Default: 8", "  Accepted: 1 to 64"),
                AdminCommand.run(s, steve, "unified", "config", "get", "limits.burst").lines());
        assertFalse(AdminCommand.run(s, steve, "unified", "config", "get", "limits.nope").success());
        assertEquals(List.of("Usage: /unified config [get <key> | set <key> <value>]"),
                AdminCommand.run(s, steve, "unified", "config", "set", "enabled").lines());

        AdminCommand.Reply denied = AdminCommand.run(s, steve, "unified", "config", "set",
                "providers.shulker_summary", "true");
        assertFalse(denied.success());
        assertTrue(denied.lines().getFirst().contains("configuration permission"), denied.lines().toString());
        assertFalse(AdminCommand.run(s, steve, "unified", "reload").success());
        assertFalse(s.live.config().shulkerSummary());
        assertTrue(audit.isEmpty());

        AdminCommand.Reply set = AdminCommand.run(s, AdminCommand.Caller.console(), "unified", "config", "set",
                "providers.shulker_summary", "true");
        assertTrue(set.success(), set.lines().toString());
        assertTrue(s.live.config().shulkerSummary());
        assertTrue(s.endpoint.offer().enabled().contains(unified.protocol.capability.ShulkerBoxSummary.GRANT),
                "the running endpoint offers it now");
        assertEquals(1, audit.size());
        assertTrue(AdminCommand.run(s, AdminCommand.Caller.console(), "unified", "reload").success());
        assertTrue(AdminCommand.run(s, steve, "unified", "status").lines()
                .contains("Configuration: revision 2 (unified-server.json; changed live with /unified config set or "
                        + "reload)"));

        List<String> online = List.of("Alex");
        assertEquals(List.of("get", "set"), AdminCommand.suggest(online, true, "config", ""));
        assertEquals(List.of("get"), AdminCommand.suggest(online, false, "config", ""));
        assertEquals(List.of("limits.burst"), AdminCommand.suggest(online, true, "config", "set", "limits.b"));
        assertEquals(List.of("limits.burst"), AdminCommand.suggest(online, false, "config", "get", "limits.b"));
        assertEquals(List.of(), AdminCommand.suggest(online, false, "config", "set", "limits.b"));
        assertEquals(List.of("8", "1", "64"), AdminCommand.suggest(online, true, "config", "set", "limits.burst", ""));
        assertEquals(List.of("true"), AdminCommand.suggest(online, true, "config", "set", "enabled", "t"));
        assertEquals(List.of("reload"), AdminCommand.suggest(online, true, "rel"));
        assertEquals(List.of(), AdminCommand.suggest(online, false, "rel"));
    }
}
