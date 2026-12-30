package unified.server.runtimetest;

import static unified.server.runtimetest.ServerRuntimeGameTest.LOGGER;
import static unified.server.runtimetest.ServerRuntimeGameTest.check;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import unified.client.era.ClientEra;
import unified.server.common.era.GameVersion;
import unified.test.era.TestEra;

/**
 * SC4 over a real network: this Fabric client (with or without QoL) joins a real Paper server, in its own process,
 * that runs the real Unified Server Paper JAR (or not). Scenarios: {@code Paper} (QoL: negotiation, exact cooldown for
 * normal and ominous spawners, target change, block replacement, frozen ticks, malformed frames, flood and recovery,
 * reconnect, invalid configuration, server stop while connected, provider disabled, plugin absent) and
 * {@code PaperNoQol} (a client without Unified is never contacted); {@code PaperTabs} (SA3.2, {@link PaperTabsScenario}).
 * Blocked, not passed, unless the person running it accepted the EULA in the isolated Paper directory.
 */
final class PaperScenario {
    private static final Pattern EXACT = Pattern.compile("Cooldown ends in (\\d+):(\\d\\d)");
    private static final Pattern STOPPED = Pattern.compile("Unified Server Paper stopped; (\\d+) open sessions"
            + " dropped \\(queries (\\d+), answered (\\d+), busy (\\d+), dropped (\\d+), ignored (\\d+)");
    private static final int FLOOD = 2_000;

    final ClientGameTestContext ctx;
    final boolean qol;
    final Path paperJar = Path.of(System.getProperty("unified_server.test.paper.server"));
    final Path plugin = Path.of(System.getProperty("unified_server.test.paper.plugin"));
    final Path dir = Path.of(System.getProperty("unified_server.test.paper.dir"));
    /** Paper's API tells when a trial spawner's cooldown ends since 1.21.4; before, nothing is offered or shown. */
    final boolean timer = !Set.of("1.21", "1.21.1", "1.21.3").contains(GameVersion.name());
    ServerProcess paper;

    PaperScenario(ClientGameTestContext ctx, boolean qol) {
        this.ctx = ctx;
        this.qol = qol;
    }

    /** Returns false when blocked (EULA not accepted in the isolated directory). */
    boolean run(String scenario) throws Exception {
        if (!AcceptanceInputs.acceptance()) {
            Files.createDirectories(dir); // the development directory; an AT3 fixture is created only by the PO
        }
        if (!Files.isDirectory(dir) || !ServerProcess.eulaAccepted(dir)) {
            LOGGER.warn("[server-runtime] {}: BLOCKED, not run: eula.txt in {} does not say eula=true. The test never"
                    + " accepts the Minecraft EULA; the person running it does, in that isolated directory.",
                    scenario, dir.toAbsolutePath());
            return false;
        }
        AcceptanceInputs.record("paper-server", paperJar);
        AcceptanceInputs.record("paper-plugin", plugin);
        if (scenario.equals("PaperLuckperms")) {
            Path luckPerms = Path.of(System.getProperty("unified_server.test.paper.luckperms"));
            AcceptanceInputs.record("luckperms", luckPerms);
            new PaperAdminScenario(this).luckPerms(luckPerms);
        } else if (scenario.equals("PaperTabs")) {
            // SA3.2: the read-only Inventory Tabs input path on real Paper (PaperTabsScenario).
            paper = ServerProcess.startPaper(paperJar, dir, plugin, null);
            try {
                join();
                new PaperTabsScenario(this).run();
                leave();
            } finally {
                paper.stop(null);
            }
        } else if (qol) {
            withPlugin();
            shulkerSummary();
            invalidConfig();
            providerDisabled();
            if (AcceptanceInputs.acceptance()) {
                new PaperAdminScenario(this).liveConfiguration();
            }
            withoutPlugin();
        } else {
            clientWithoutUnified();
        }
        return true;
    }

    private void withPlugin() throws Exception {
        paper = ServerProcess.startPaper(paperJar, dir, plugin, null);
        try {
            join();
            check(ctx.computeOnClient(mc -> QolProbe.session()) != null, "paper: negotiated (HELLO and WELCOME)");
            check(ctx.computeOnClient(mc -> QolProbe.hasCooldownGrant()) == timer,
                    "paper: the timer is offered exactly where Paper has it");
            check(paper.since(0).stream().filter(l -> l.contains(" enabled: protocol 1"))
                    .allMatch(l -> l.contains("unified:trial_spawner_cooldown") == timer), "paper: start-up capabilities");
            EntityTitleScenario.run(ctx, paper::command, "paper");
            if (AcceptanceInputs.acceptance()) {
                PaperAdminScenario.consoleDiagnostics(paper, ctx);
            }
            coolingSpawner(36_000);
            checkCooldown(29 * 60, 30 * 60, "30 minutes left");
            expectLine("State: Cooling down");
            paper.command("setblock 0 100 2 trial_spawner[trial_spawner_state=waiting_for_players]");
            ctx.waitTicks(10);
            check(lines().stream().noneMatch(l -> l.startsWith("Cooldown")), "paper: no cooldown line when idle");
            coolingSpawner(1_200);
            checkCooldown(-1, 60, "the new, shorter cooldown");
            paper.command("setblock 0 100 2 trial_spawner[trial_spawner_state=cooldown,ominous=true]{cooldown_ends_at:"
                    + (paper.gameTime() + 2_400) + "L}");
            ctx.waitTicks(10);
            checkCooldown(60, 120, "ominous variant");
            LOGGER.info("[server-runtime] paper: cooldown shown (timer {}); lines {}", timer, lines());

            // Block replacement: the target is no longer a trial spawner, so no server time is shown.
            paper.command("setblock 0 100 2 stone");
            ctx.waitTicks(20);
            check(lines().stream().noneMatch(l -> l.startsWith("Cooldown")), "paper: no cooldown on a replaced block");

            // Frozen server ticks: the server says so and the client shows the time without counting down.
            if (timer) {
                coolingSpawner(6_000);
                waitForExact();
                paper.command("tick freeze");
                check(waitForLine("Cooldown paused, "), "paper: frozen ticks shown as paused");
                paper.command("tick unfreeze");
                waitForExact(20 * 25);
            }

            // Malformed frames over the connection: answered at most with FAILURE, never a disconnect.
            ctx.runOnClient(mc -> Frames.garbage(50));
            ctx.waitTicks(40);
            check(ctx.computeOnClient(mc -> mc.player != null && mc.level != null), "paper: connected after garbage");

            // Overload over the real connection: 2,000 queries in one client tick, then normal use again.
            ctx.runOnClient(mc -> Frames.queries(FLOOD, 1_000_001));
            ctx.waitTicks(40);
            check(ctx.computeOnClient(mc -> mc.player != null && mc.level != null), "paper: still connected");
            coolingSpawner(4_800);
            checkCooldown(180, 240, "answered again after the flood");

            leave();
            join();
            check(ctx.computeOnClient(mc -> QolProbe.session()) != null, "paper: negotiated again after reconnect");
            coolingSpawner(1_200);
            checkCooldown(-1, 60, "answered after reconnect");
            leave();
        } catch (Throwable failure) {
            // Stop the server without letting the counter checks below hide the original failure.
            try {
                stop();
            } catch (Throwable stopFailure) {
                failure.addSuppressed(stopFailure);
            }
            throw failure;
        }
        {
            Matcher stats = stop();
            check(Integer.parseInt(stats.group(1)) == 0, "paper: disconnect cleared every session");
            long busy = Long.parseLong(stats.group(4));
            long dropped = Long.parseLong(stats.group(5));
            LOGGER.info("[server-runtime] paper: server counters queries {}, answered {}, busy {}, dropped {}",
                    stats.group(2), stats.group(3), busy, dropped);
            check(busy <= 10, "paper: bounded BUSY replies under a flood, " + busy);
            check(dropped >= FLOOD - 50, "paper: the flood was dropped unread, " + dropped);
        }
    }

    /** An unreadable config.json: the plugin warns, keeps the file and runs with the defaults. */
    private void invalidConfig() throws Exception {
        paper = ServerProcess.startPaper(paperJar, dir, plugin, "{ this is not json");
        try {
            join();
            check(ctx.computeOnClient(mc -> QolProbe.session()) != null, "invalid config: negotiated on defaults");
            check(ctx.computeOnClient(mc -> QolProbe.hasCooldownGrant()) == timer, "invalid config: provider defaults");
            // Server stops while the client is connected: the client is disconnected and drops its session.
            paper.command("stop");
            ctx.waitFor(mc -> mc.level == null, 20 * 120);
            check(ctx.computeOnClient(mc -> QolProbe.session()) == null, "server stopped: session dropped");
            ctx.runOnClient(mc -> ClientEra.open(mc, new TitleScreen()));
            ctx.waitForScreen(TitleScreen.class);
        } finally {
            paper.close();
        }
    }

    private void providerDisabled() throws Exception {
        paper = ServerProcess.startPaper(paperJar, dir, plugin,
                "{\"providers\": {\"trial_spawner_cooldown\": false}}");
        try {
            join();
            check(ctx.computeOnClient(mc -> QolProbe.session()) != null, "provider off: still negotiated");
            check(!ctx.computeOnClient(mc -> QolProbe.hasCooldownGrant()), "provider off: capability not offered");
            coolingSpawner(36_000);
            ctx.waitTicks(40);
            expectLine("State: Cooling down");
            check(lines().stream().noneMatch(l -> l.matches(".*[0-9].*")), "provider off: no time, client-only");
            leave();
        } finally {
            stopAndCountSessions();
        }
    }

    /**
     * SC8.1 (BUG-SC8-01): the authoritative Shulker summary over a real Paper connection, opted in. Before SC8.1 the
     * client's HELLO could reach Paper before its own channel registration, Paper dropped the WELCOME and Target Info
     * stayed client-only although the server listed a session.
     */
    private void shulkerSummary() throws Exception {
        paper = ServerProcess.startPaper(paperJar, dir, plugin, "{\"providers\": {\"shulker_summary\": true}}");
        try {
            join();
            check(ctx.computeOnClient(mc -> QolProbe.session()) != null, "shulker: negotiated (HELLO and WELCOME)");
            paper.command("setblock 0 100 2 minecraft:shulker_box{Items:[{Slot:0b,id:\"minecraft:dirt\",count:16},"
                    + "{Slot:1b,id:\"minecraft:stone\",count:64}]}");
            check(waitForLine("Contents: 2/27 slots"), "paper: authoritative Shulker summary in " + lines());
            LOGGER.info("[server-runtime] paper: Shulker summary shown; lines {}", lines());
            coolingSpawner(36_000);
            checkCooldown(29 * 60, 30 * 60, "with the Shulker summary on");
            if (AcceptanceInputs.acceptance()) {
                // SC8.1-01 (4): irrelevant targets send no query.
                long before = PaperAdminScenario.queries(paper);
                for (String target : List.of("stone", "grass_block", "air")) {
                    paper.command("setblock 0 100 2 " + target);
                    ctx.waitTicks(60);
                }
                paper.command("summon minecraft:husk 0.5 100 2.5 {NoAI:1b,Silent:1b}");
                ctx.waitTicks(100);
                long after = PaperAdminScenario.queries(paper);
                check(after == before, "paper: no query for stone, grass or a husk, sent " + (after - before));
                paper.command("kill @e[type=minecraft:husk]");
            }
            paper.command("setblock 0 100 2 air");
            OwnerScenario.run(ctx, paper::command, this::lines, "paper");
            ProgressScenario.run(ctx, paper::command, this::lines, "paper", true);
            TimersScenario.run(ctx, paper::command, this::lines, "paper");
            paper.command("setblock 0 100 2 stone");
            leave();
        } finally {
            stopAndCountSessions();
        }
    }

    private void withoutPlugin() throws Exception {
        paper = ServerProcess.startPaper(paperJar, dir, null, null);
        try {
            join();
            check(ctx.computeOnClient(mc -> QolProbe.session()) == null, "no plugin: no session");
            coolingSpawner(36_000);
            ctx.waitTicks(40);
            expectLine("State: Cooling down");
            check(lines().stream().noneMatch(l -> l.matches(".*[0-9].*")), "no plugin: client-only lines");
            leave();
        } finally {
            paper.stop(null);
        }
    }

    private void clientWithoutUnified() throws Exception {
        paper = ServerProcess.startPaper(paperJar, dir, plugin, null);
        try {
            join();
            coolingSpawner(36_000);
            ctx.waitTicks(100);
            check(ctx.computeOnClient(mc -> mc.player != null && mc.level != null), "no QoL: normal gameplay");
            leave();
        } finally {
            int open = stopAndCountSessions();
            check(open == 0, "no QoL: never negotiated, " + open + " sessions");
        }
    }

    int stopAndCountSessions() {
        return Integer.parseInt(stop().group(1));
    }

    Matcher stop() {
        String line = paper.stop(l -> STOPPED.matcher(l).find());
        Matcher m = STOPPED.matcher(line);
        m.find();
        return m;
    }

    void join() {
        String address = "127.0.0.1:" + paper.port;
        ctx.runOnClient(mc -> ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address),
                new ServerData("Unified SC4 Paper", address, ServerData.Type.OTHER), false, null));
        ctx.waitFor(mc -> mc.player != null && mc.level != null && ClientEra.screen(mc) == null, 20 * 120);
        paper.command("gamemode creative @a");
        paper.command("difficulty peaceful");
        paper.command(TestEra.gameRule("random_tick_speed", 0));
        paper.command("fill -3 99 -3 3 99 5 stone");
        paper.command("fill -3 100 -3 3 103 5 air");
        // Eye height 1.62: yaw 0 faces south; pitch 29 aims at the centre of the block two metres ahead.
        paper.command("tp @a 0.5 100 0.5 0 29");
        ctx.waitTicks(80); // chunks, the channel announcement and the handshake
    }

    void leave() {
        ServerRuntimeGameTest.leaveServer(ctx);
        ctx.waitTicks(20);
        if (qol) {
            check(ctx.computeOnClient(mc -> QolProbe.session()) == null, "no session after leaving Paper");
        }
    }

    void coolingSpawner(long ticks) {
        long now = paper.gameTime();
        paper.command("setblock 0 100 2 air");
        if (qol) {
            // Let the client see the air first: a new target, so no earlier answer stands in for the new spawner
            // until its revalidation (a same-tick replacement looks like the same target to the client).
            for (int i = 0; i < 100 && lines().stream().anyMatch(l -> l.startsWith("State:")); i++) {
                ctx.waitTicks(1);
            }
        }
        paper.command("setblock 0 100 2 trial_spawner[trial_spawner_state=cooldown]{cooldown_ends_at:"
                + (now + ticks) + "L}");
        ctx.waitTicks(10);
    }

    /** The exact time within {@code (above, atMost]} seconds; without the timer the state alone, never a time. */
    void checkCooldown(int above, int atMost, String what) {
        if (timer) {
            int seconds = waitForExact();
            check(seconds > above && seconds <= atMost, "paper: " + what + ", was " + seconds + " s");
            return;
        }
        check(waitForLine("State: Cooling down"), "paper: " + what + ", the state in " + lines());
        ctx.waitTicks(40);
        check(lines().stream().noneMatch(l -> l.startsWith("Cooldown")), "paper: " + what + ", no time in " + lines());
    }

    int waitForExact() {
        return waitForExact(200);
    }

    /** Longer waits where only the client's revalidation (10 s TTL plus grace) can bring the new answer. */
    int waitForExact(int ticks) {
        for (int i = 0; i < ticks; i++) {
            for (String line : lines()) {
                Matcher m = EXACT.matcher(line);
                if (m.matches()) {
                    return Integer.parseInt(m.group(1)) * 60 + Integer.parseInt(m.group(2));
                }
            }
            ctx.waitTicks(1);
        }
        throw new AssertionError("paper: no exact cooldown line in " + lines());
    }

    boolean waitForLine(String prefix) {
        for (int i = 0; i < 20 * 15; i++) {
            if (lines().stream().anyMatch(l -> l.startsWith(prefix))) {
                return true;
            }
            ctx.waitTicks(1);
        }
        return false;
    }

    void expectLine(String text) {
        List<String> lines = lines();
        check(lines.contains(text), "paper: line \"" + text + "\" in " + lines);
    }

    List<String> lines() {
        return ctx.computeOnClient(mc -> QolProbe.lines());
    }
}
