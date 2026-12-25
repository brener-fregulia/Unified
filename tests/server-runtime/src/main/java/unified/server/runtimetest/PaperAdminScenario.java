package unified.server.runtimetest;

import unified.test.era.TestEra;
import static unified.server.runtimetest.ServerRuntimeGameTest.check;

import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.SharedConstants;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.network.chat.Component;
import unified.test.acceptance.AcceptanceEvidence;

/**
 * AT3 on a real Paper 26.3 process in the PO-authorized fixture: console diagnostics (SC7-01, SC7-02), live
 * configuration from a disabled start with audit lines and the saved file (SC7-04, SC9.1-03), and an isolated
 * LuckPerms fixture for {@code unified.admin} and {@code unified.admin.config} (SC9.1-04) with chat presentation
 * (SC9.1-06).
 */
final class PaperAdminScenario {
    private static final Pattern QUERIES = Pattern.compile("Queries: (\\d+), answers: (\\d+)");
    private static final Pattern SUMMARY = Pattern.compile("Summary: \\d+ PASS, \\d+ WARN, 0 FAIL");
    private static final String NEEDS = "Changing the configuration needs the configuration permission";

    private final PaperScenario paper;
    private final ClientGameTestContext ctx;

    PaperAdminScenario(PaperScenario paper) {
        this.paper = paper;
        this.ctx = paper.ctx;
    }

    /** With a QoL client connected to the plugin on its defaults. */
    static void consoleDiagnostics(ServerProcess server, ClientGameTestContext ctx) {
        List<String> start = server.since(0);
        check(start.stream().anyMatch(l -> l.contains("Unified Server Paper ") && l.contains(" enabled: protocol 1")),
                "paper: start-up line");
        check(start.stream().anyMatch(l -> l.contains("Commands: /unified and /unifiedserver:unified (permission "
                + "unified.admin)")), "paper: command labels");
        check(server.console("unified help", "unified reload").stream().anyMatch(l -> l.contains("/unified status")),
                "paper: help");
        List<String> status = server.console("unified status", "Updates:");
        check(status.contains("Companion: enabled and running") && status.contains("Active sessions: 1"),
                "paper: status " + status);
        check(status.stream().anyMatch(l -> l.startsWith("Platform: Paper") && l.endsWith("Minecraft " + SharedConstants.getCurrentVersion().name())),
                "paper: platform " + status);
        check(server.console("unified validate", "Local checks only").stream()
                .anyMatch(l -> SUMMARY.matcher(l).matches()), "paper: validate 0 FAIL");
        // UPD2: off by default; without a production key the running server says so and asks nothing.
        check(status.contains("Updates: not checked (updates.check is off)"), "paper: update check off " + status);
        int updateLog = server.mark();
        server.console("unified config set updates.check true", "updates.check");
        check(server.since(updateLog).stream().anyMatch(l -> l.contains(
                "Update check: this build cannot verify releases")), "paper: update check log line");
        status = server.console("unified status", "Updates:");
        check(status.contains("Updates: this build cannot verify releases"), "paper: update status " + status);
        server.console("unified config set updates.check false", "updates.check");
        String name = ctx.computeOnClient(mc -> mc.getUser().getName());
        String uuid = ctx.computeOnClient(mc -> mc.player.getUUID().toString());
        List<String> player = server.console("unified player " + name, "Client channel:");
        check(player.contains(name + ": negotiated Unified session") && player.contains("Protocol: 1"),
                "paper: player " + player);
        check(player.stream().noneMatch(l -> l.contains(uuid)), "paper: no UUID in the player view");
        check(server.console("unified player Nobody", "Nobody").contains("No online player named Nobody"),
                "paper: absent player");
        check(server.console("unifiedserver:unified stats", "Last query outcome").stream()
                .anyMatch(l -> l.startsWith("Queries: ")), "paper: namespaced label");
    }

    static long queries(ServerProcess server) {
        Matcher m = QUERIES.matcher(String.join("\n", server.console("unified stats", "Last query outcome")));
        check(m.find(), "paper: stats counters");
        return Long.parseLong(m.group(1));
    }

    /** SC7-04 and SC9.1-03: a disabled start, live enable, provider off, low limits, live disable. */
    void liveConfiguration() throws Exception {
        paper.paper = ServerProcess.startPaper(paper.paperJar, paper.dir, paper.plugin, "{\"enabled\": false}");
        ServerProcess server = paper.paper;
        Path file = paper.dir.resolve("plugins/UnifiedServer/config.json");
        try {
            check(server.since(0).stream().anyMatch(l -> l.contains("disabled by config.json")),
                    "paper: disabled start-up line");
            List<String> status = server.console("unified status", "Active sessions:");
            check(status.stream().anyMatch(l -> l.startsWith("Companion: disabled by config.json")), "paper: "
                    + status);
            check(server.console("unified validate", "Local checks only").stream()
                    .anyMatch(l -> SUMMARY.matcher(l).matches()), "paper: disabled validate has no FAIL");
            paper.join();
            check(ctx.computeOnClient(mc -> QolProbe.session()) == null, "paper disabled: no session");
            int mark = server.mark();
            List<String> on = server.console("unified config set enabled true", "must reconnect");
            check(on.stream().anyMatch(l -> l.startsWith("Config updated (revision ")), "paper: enabled live " + on);
            check(server.since(mark).stream().anyMatch(l -> l.contains("Unified Server configuration revision ")
                    && l.contains("enabled false -> true by ")), "paper: audit line");
            check(FabricTcpScenario.read(file).contains("\"enabled\": true"), "paper: saved enabled");
            paper.coolingSpawner(36_000);
            ctx.waitTicks(40);
            check(paper.lines().stream().noneMatch(l -> l.startsWith("Cooldown ends")),
                    "paper: client-only before reconnecting");
            paper.leave();
            paper.join();
            check(ctx.computeOnClient(mc -> QolProbe.session()) != null, "paper: negotiated after reconnect");
            paper.coolingSpawner(2_400);
            int seconds = paper.waitForExact();
            check(seconds > 60 && seconds <= 120, "paper: exact after live enable, was " + seconds);

            AdminProtocolScenario.guest(ctx, "paper"); // SC9.2 over Paper's plugin channel
            ServerSettingsUiScenario.guest(ctx, "paper"); // SC9.3
            server.console("unified config set providers.trial_spawner_cooldown false", "trial_spawner_cooldown");
            // SC9.2: OFFER_CHANGED, then a new session without the provider.
            ctx.waitFor(mc -> QolProbe.session() != null && !QolProbe.hasCooldownGrant(), 200);
            check(ctx.computeOnClient(mc -> QolProbe.offerChanges()) >= 1, "paper: renegotiated after OFFER_CHANGED");
            paper.coolingSpawner(36_000);
            ctx.waitTicks(60);
            paper.expectLine("State: Cooling down");
            check(paper.lines().stream().noneMatch(l -> l.startsWith("Cooldown ends")), "paper: provider off live");
            server.console("unified config set providers.trial_spawner_cooldown true", "trial_spawner_cooldown");
            ctx.waitFor(mc -> QolProbe.hasCooldownGrant(), 200);

            server.console("unified config set limits.requests_per_second 1", "requests_per_second");
            for (int i = 0; i < 6; i++) {
                paper.coolingSpawner(1_200 + 200L * i);
                check(paper.waitForLine("State: Cooling down"), "paper: client-only line under low limits");
            }
            check(ctx.computeOnClient(mc -> mc.player != null && mc.level != null), "paper: low limits connected");

            List<String> off = server.console("unified config set enabled false", "Reconnect after");
            check(off.contains("Companion disabled. All sessions ended (BYE)."), "paper: disabled live " + off);
            ctx.waitFor(mc -> QolProbe.session() == null, 200);
            check(server.console("unified status", "Active sessions:").stream()
                    .anyMatch(l -> l.startsWith("Companion: disabled")), "paper: status disabled");
            paper.leave();
        } finally {
            server.stop(null);
        }
        check(server.since(0).stream().noneMatch(l -> l.contains("Error occurred while enabling UnifiedServer")
                || l.contains("Could not pass event")), "paper: no plugin error in the log");
    }

    /** SC9.1-04, SC7-02 and SC9.1-06 with LuckPerms. */
    void luckPerms(Path luckPermsJar) throws Exception {
        paper.paper = ServerProcess.startPaper(paper.paperJar, paper.dir, paper.plugin, null, List.of(luckPermsJar));
        ServerProcess server = paper.paper;
        try {
            List<String> info;
            try {
                // "Bukkit" (the platform value) is never translated; the labels are, and on a fresh fixture
                // LuckPerms prints raw translation keys until its downloaded translations are loaded.
                info = server.console("lp info", "Bukkit");
            } catch (AssertionError e) {
                if (server.since(0).stream().anyMatch(l -> l.contains("[LuckPerms] Successfully enabled"))) {
                    throw e; // it started: a wrong expectation, not a missing prerequisite
                }
                AcceptanceEvidence.blocked("LuckPerms did not start in the fixture (it downloads its own libraries"
                        + " on first start; check network access for that fixture)");
                return;
            }
            check(info.stream().anyMatch(l -> l.contains("5.5.95")), "LuckPerms 5.5.95 running: " + info);
            // Later steps match LuckPerms replies that carry their arguments: wait for the translated messages.
            for (int i = 0; i < 60 && info.stream().anyMatch(l -> l.contains("luckperms.command.")); i++) {
                ctx.waitTicks(20);
                info = server.console("lp info", "Bukkit");
            }
            check(info.stream().noneMatch(l -> l.contains("luckperms.command.")), "LuckPerms translations: " + info);
            paper.join();
            String name = ctx.computeOnClient(mc -> mc.getUser().getName());

            // A player without unified.admin: the command does not exist for them.
            ChatCapture.clear();
            send("unified status");
            ctx.waitTicks(40);
            check(ChatCapture.texts().stream().noneMatch(t -> t.contains("Companion:")), "no permission: no report");
            check(ctx.computeOnClient(mc -> !TestEra.hasCommand(mc, "unified")),
                    "no permission: /unified not in the command tree");

            // Granted unified.admin through LuckPerms only (not an operator): read-only.
            server.console("lp user " + name + " permission set unified.admin true", "unified.admin");
            ctx.waitFor(mc -> TestEra.hasCommand(mc, "unified"), 200);
            ChatCapture.clear();
            send("unified config");
            ctx.waitFor(mc -> ChatCapture.texts().stream().anyMatch(t -> t.startsWith("  log_rejections")), 200);
            List<Component> listing = ChatCapture.messages();
            check(listing.stream().anyMatch(c -> c.getString().equals("General") && c.getStyle().isBold())
                    && listing.stream().anyMatch(c -> c.getString().equals("Limits") && c.getStyle().isBold()),
                    "paper chat: bold section headings " + ChatCapture.texts());
            String burst = config(server, "limits.burst");
            ChatCapture.clear();
            send("unified config set limits.burst 4");
            ctx.waitFor(mc -> ChatCapture.texts().stream().anyMatch(t -> t.contains(NEEDS)), 200);
            check(config(server, "limits.burst").equals(burst), "unified.admin alone cannot change the config");

            // An operator without unified.admin.config is refused too (default: false).
            server.console("op " + name, name);
            ctx.waitTicks(20);
            ChatCapture.clear();
            send("unified config set limits.burst 4");
            ctx.waitFor(mc -> ChatCapture.texts().stream().anyMatch(t -> t.contains(NEEDS)), 200);

            // Granted: applied, one audit line naming the player.
            server.console("lp user " + name + " permission set unified.admin.config true", "unified.admin.config");
            int mark = server.mark();
            ChatCapture.clear();
            send("unified config set limits.burst 4");
            ctx.waitFor(mc -> ChatCapture.texts().stream().anyMatch(t -> t.startsWith("Config updated")), 200);
            check(config(server, "limits.burst").equals("4"), "granted: applied");
            ctx.waitTicks(10);
            check(server.since(mark).stream().anyMatch(l -> l.contains("limits.burst " + burst + " -> 4 by " + name)
                    && l.contains("via command")), "audit line names the player: " + server.since(mark));

            // Revoked while online: refused again without reconnecting.
            server.console("lp user " + name + " permission unset unified.admin.config", "unified.admin.config");
            ChatCapture.clear();
            send("unified config set limits.burst 5");
            ctx.waitFor(mc -> ChatCapture.texts().stream().anyMatch(t -> t.contains(NEEDS)), 200);
            check(config(server, "limits.burst").equals("4"), "revoked: refused");
            server.console("unified config set limits.burst " + burst, "limits.burst");
            ctx.takeScreenshot("at3-paper-luckperms");
            paper.leave();
        } catch (Throwable failure) {
            // Stop the server without letting the session check below hide the original failure.
            try {
                paper.stopAndCountSessions();
            } catch (Throwable stopFailure) {
                failure.addSuppressed(stopFailure);
            }
            throw failure;
        }
        int open = paper.stopAndCountSessions();
        check(open == 0, "luckperms: every session cleared, " + open);
    }

    private void send(String command) {
        ctx.runOnClient(mc -> mc.getConnection().sendCommand(command));
    }

    private static String config(ServerProcess server, String key) {
        return server.console("unified config get " + key, "Accepted:").stream()
                .filter(l -> l.startsWith("  Current: ")).map(l -> l.substring("  Current: ".length())).findFirst()
                .orElseThrow(() -> new AssertionError("paper: no current value for " + key));
    }
}
