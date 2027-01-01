package unified.server.runtimetest;

import java.io.File;
import java.io.IOException;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.test.acceptance.AcceptanceEvidence;
import unified.test.era.TestEra;

/**
 * Runtime checks for SC2 with the real production JARs (docs/architecture/unified-server-companion.md §8). Scenario
 * from {@code unified_server.test.scenario}: Companion (QoL and Unified Server Fabric), QolOnly, ServerOnly, and since
 * SC4 Paper and PaperNoQol ({@link PaperScenario}: a real Paper server with Unified Server Paper). Each
 * scenario runs a singleplayer world (integrated server; in-memory connection). QoL and companion classes are touched
 * only through {@link QolProbe} and {@link CompanionProbe}, and only when that mod is installed in this JVM.
 *
 * <p>AT3 (docs/architecture/autonomous-acceptance.md): under the acceptance runner ({@code unified.acceptance.case})
 * a missing PO-accepted EULA is BLOCKED instead of a silent skip. LanHost and LanGuest run {@link LanScenario}.
 *
 * <p>AT3.1: FabricDedicated, FabricDedicatedNoCompanion and FabricDedicatedVanilla run a Fabric dedicated server in its
 * own JVM ({@link ServerProcess#startFabric}) in the PO's fixture, with the production Unified Server Fabric JAR (or
 * not) on the server and Unified Client (or not) on the client; the client joins it over loopback TCP like any player,
 * and a real process restart re-reads the configuration written to disk while the server was stopped.
 */
public final class ServerRuntimeGameTest implements FabricClientGameTest {
    static final Logger LOGGER = LoggerFactory.getLogger("unified_server_runtime_test");
    private static final String PROTOCOL = "io_github_brener_fregulia_protocol";
    private static final String CORE = "unified_server_common";
    static final Pattern EXACT = Pattern.compile("Cooldown ends in (\\d+):(\\d\\d)");

    ClientGameTestContext ctx;
    /** The integrated server (singleplayer and LAN); not set for a dedicated process. */
    TestServerContext server;
    /** The server under test, wherever it runs. */
    ServerSide side;
    /** The dedicated server process (AT3.1), or null. */
    ServerProcess process;
    boolean qol;
    /** Unified Server runs on the server under test (in this JVM for integrated runs, in the server's for dedicated). */
    boolean companion;
    /** BUG-TI-01: the Player List scenario on a Fabric dedicated server, without the companion. */
    private boolean playerList;

    @Override
    public void runTest(ClientGameTestContext context) {
        ctx = AcceptanceEvidence.nested(context);
        if (AcceptanceInputs.acceptance()) {
            AcceptanceEvidence.run(context, this::scenario);
        } else {
            scenario();
        }
    }

    private void scenario() {
        String scenario = System.getProperty("unified_server.test.scenario", "?");
        String network = System.getProperty("unified_server.test.network", "all");
        qol = FabricLoader.getInstance().isModLoaded("unified_client");
        companion = FabricLoader.getInstance().isModLoaded("unified_server");
        ChatCapture.install();
        LogCapture.install();
        if (AcceptanceInputs.acceptance()) {
            AcceptanceInputs.recordFabricMods();
        }
        if (scenario.equals("Sa1Fabric")) {
            // SA1 development-only Shulker Access prototypes (never distributed; shulker-access-v1.md §14).
            check(qol && !companion, "SA1 Fabric: Unified Client only (integrated server)");
            ctx.waitForScreen(TitleScreen.class);
            unified.server.runtimetest.sa1.PanelPrototype.install();
            new unified.server.runtimetest.sa1.Sa1FabricScenario(ctx).run();
            LOGGER.info("[server-runtime] {} passed", scenario);
            return;
        }
        if (scenario.equals("Sa3Storage")) {
            check(qol && !companion, "SA3 storage: production client with integrated server");
            ctx.waitForScreen(TitleScreen.class);
            new unified.server.runtimetest.sa2.Sa2FabricScenario(ctx).storage();
            LOGGER.info("[server-runtime] {} passed", scenario);
            return;
        }
        if (scenario.equals("Sa2Fabric")) {
            // SA2 Shulker Access on the integrated host, production Unified Client (shulker-access-v1.md §17).
            check(qol && !companion, "SA2 Fabric: Unified Client only (integrated server)");
            ctx.waitForScreen(TitleScreen.class);
            new unified.server.runtimetest.sa2.Sa2FabricScenario(ctx).run();
            LOGGER.info("[server-runtime] {} passed", scenario);
            return;
        }
        if (scenario.equals("Sa1Paper")) {
            ctx.waitForScreen(TitleScreen.class);
            boolean ran;
            try {
                ran = new Sa1PaperScenario(ctx).run();
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new AssertionError(scenario + " failed", e);
            }
            LOGGER.info("[server-runtime] {} {}", scenario, ran ? "passed" : "BLOCKED (not run)");
            if (!ran && AcceptanceInputs.acceptance()) {
                AcceptanceEvidence.blocked("missing PO-accepted eula.txt in the isolated Paper 26.3 fixture");
            }
            return;
        }
        if (scenario.equals("PaperSa4Unqualified")) {
            check(qol && !companion, "SA4 refusal: Unified Client only");
            ctx.waitForScreen(TitleScreen.class);
            try {
                paperSa4Unqualified();
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            LOGGER.info("[server-runtime] {} passed", scenario);
            return;
        }
        if (scenario.equals("PaperSa4")) {
            // SA4: Paper Shulker Access, host side of the two-client TCP case (guest: Sa3Guest).
            check(qol && !companion, "SA4 host: Unified Client only");
            ctx.waitForScreen(TitleScreen.class);
            try {
                paperSa4();
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            LOGGER.info("[server-runtime] {} passed", scenario);
            return;
        }
        if (scenario.startsWith("Paper")) {
            // SC4: a real Paper server in its own process; the client has no Fabric server companion.
            check(!companion, "no Fabric companion in a Paper scenario");
            check(qol == !scenario.equals("PaperNoQol"), "QoL installed: " + qol);
            ctx.waitForScreen(TitleScreen.class);
            boolean ran;
            try {
                ran = new PaperScenario(ctx, qol).run(scenario);
            } catch (RuntimeException e) {
                throw e; // includes BLOCKED evidence, which must keep its verdict
            } catch (Exception e) {
                throw new AssertionError(scenario + " failed", e);
            }
            LOGGER.info("[server-runtime] {} {}", scenario, ran ? "passed" : "BLOCKED (not run)");
            if (!ran && AcceptanceInputs.acceptance()) {
                AcceptanceEvidence.blocked("missing PO-accepted eula.txt in the isolated Paper 26.3 fixture");
            }
            return;
        }
        if (scenario.equals("Sa3Guest")) {
            check(qol && !companion, "SA3 guest client only");
            ctx.waitForScreen(TitleScreen.class);
            new Sa3TcpScenario(this, false).run(0);
            return;
        }
        if (scenario.equals("VanillaDedicatedTabs")) {
            // SA3.4: Unified Client on Mojang's own dedicated server (no loader, no mod).
            check(qol && !companion, "vanilla dedicated: Unified Client only");
            ctx.waitForScreen(TitleScreen.class);
            Path dir = Path.of(System.getProperty("unified_server.test.fabric.dir"));
            if (!ServerProcess.eulaAccepted(dir)) {
                if (AcceptanceInputs.acceptance()) {
                    AcceptanceEvidence.blocked("missing PO-accepted eula.txt in the isolated server fixture");
                }
                LOGGER.warn("[server-runtime] vanilla dedicated part SKIPPED: {} has no eula=true written by a person", dir);
                return;
            }
            Path install = Path.of(System.getProperty("unified_server.test.fabric.install"));
            if (AcceptanceInputs.acceptance()) {
                AcceptanceInputs.record("minecraft-server", install.resolve("server.jar"));
            }
            int port = freePort();
            try (ServerProcess vanilla = ServerProcess.startVanilla(install, dir, port)) {
                use(vanilla);
                connect(port);
                setUp();
                new VanillaTabsScenario(this, vanilla).run();
                disconnect();
            } catch (IOException e) {
                throw new AssertionError("the vanilla dedicated server failed to start", e);
            }
            process = null;
            LOGGER.info("[server-runtime] {} passed", scenario);
            return;
        }
        if (scenario.startsWith("FabricDedicated") || scenario.endsWith("ForgeDedicated")) {
            check(!companion, "dedicated: no server companion inside the client");
            check(qol == !scenario.equals("FabricDedicatedVanilla"), "Unified Client installed: " + qol);
            companion = !scenario.equals("FabricDedicatedNoCompanion") && !scenario.equals("FabricDedicatedPlayerList")
                    && !scenario.equals("FabricDedicatedContainerAccess");
            playerList = scenario.equals("FabricDedicatedPlayerList");
            ctx.waitForScreen(TitleScreen.class);
            try {
                dedicatedProcess();
            } catch (IOException e) {
                throw new AssertionError("Fabric dedicated server failed to start", e);
            }
            LOGGER.info("[server-runtime] {} passed", scenario);
            return;
        }
        if (scenario.startsWith("Lan")) {
            check(qol && !companion, "LAN: Unified Client only");
            ctx.waitForScreen(TitleScreen.class);
            new LanScenario(this, scenario.equals("LanHost")).run();
            LOGGER.info("[server-runtime] {} passed", scenario);
            return;
        }
        check(qol == !scenario.equals("ServerOnly"), "QoL installed: " + qol);
        check(companion == !scenario.equals("QolOnly"), "companion installed: " + companion);
        long protocols = FabricLoader.getInstance().getAllMods().stream()
                .filter(m -> m.getMetadata().getId().equals(PROTOCOL)).count();
        check(protocols == 1, "one protocol library copy, found " + protocols);
        long cores = FabricLoader.getInstance().getAllMods().stream()
                .filter(m -> m.getMetadata().getId().equals(CORE)).count();
        check(cores == 1, "one companion core copy (SC8), found " + cores);
        ctx.waitForScreen(TitleScreen.class);

        // Dedicated servers run in their own JVM since AT3.1 (the FabricDedicated scenarios).
        check(!network.equals("dedicated"), "the dedicated part is the FabricDedicated scenarios");
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            server = world.getServer();
            side = ServerSide.inProcess(server, companion);
            TestEra.waitForChunks(world);
            run("singleplayer");
            if (AcceptanceInputs.acceptance() && companion) {
                new FabricTcpScenario(this).integratedDiagnostics();
            }
        }
        if (qol) {
            ctx.waitTicks(5);
            check(ctx.computeOnClient(mc -> QolProbe.session()) == null, "no session after leaving");
        }
        LOGGER.info("[server-runtime] {} passed", scenario);
    }

    /**
     * AT3.1: the Fabric dedicated server in its own JVM, in the PO-authorized fixture. First process: the SC2 checks
     * and the AT3 checks with the first connection, then disconnect, reconnect and cleanup. Then the process stops; the
     * configuration file and ops.json are changed on disk while it is down, and a second process must load them.
     */
    private void dedicatedProcess() throws IOException {
        Path dir = Path.of(System.getProperty("unified_server.test.fabric.dir"));
        if (!ServerProcess.eulaAccepted(dir)) {
            if (AcceptanceInputs.acceptance()) {
                AcceptanceEvidence.blocked("missing PO-accepted eula.txt in the isolated server fixture");
            }
            LOGGER.warn("[server-runtime] dedicated part SKIPPED: {} has no eula=true written by a person", dir);
            return;
        }
        Path install = Path.of(System.getProperty("unified_server.test.fabric.install"));
        List<Path> mods = Arrays.stream(System.getProperty("unified_server.test.fabric.mods", "")
                .split(File.pathSeparator)).filter(m -> !m.isBlank()).map(Path::of).toList();
        // R4-S1: the companion is the universal unified-server-<v>.jar or the unified-server-<v>-fabric.jar fallback.
        check(mods.stream().anyMatch(m -> m.getFileName().toString().startsWith("unified-server-"))
                == companion, "server mods match the scenario: " + mods);
        if (AcceptanceInputs.acceptance()) {
            for (Path mod : mods) {
                AcceptanceInputs.record("server-mod", mod);
            }
            if (System.getProperty("unified_server.test.loader") == null) {
                AcceptanceInputs.record("fabric-server-launcher", install.resolve("fabric-server-launch.jar"));
                AcceptanceInputs.record("minecraft-server", install.resolve("server.jar"));
            }
        }
        int port = freePort();
        if ("FabricDedicatedSa3".equals(System.getProperty("unified_server.test.scenario"))) {
            try (ServerProcess dedicated = ServerProcess.startFabric(install, dir, mods, port)) {
                use(dedicated);
                new Sa3TcpScenario(this, true).run(port);
            }
            return;
        }
        if ("FabricDedicatedContainerAccess".equals(System.getProperty("unified_server.test.scenario"))) {
            // CA1–3: real spawn protection and a real refusal; the client carries Unified Client, the server nothing.
            try (ServerProcess server = ServerProcess.startFabric(install, dir, mods, port, 16)) {
                use(server);
                connect(port);
                setUp();
                new ContainerAccessScenario(ctx, server).run();
                disconnect();
            }
            process = null;
            return;
        }
        if ("FabricDedicatedQuitPing".equals(System.getProperty("unified_server.test.scenario"))) {
            try (ServerProcess server = ServerProcess.startFabric(install, dir, mods, port)) {
                use(server);
                new QuitPingScenario(this, server).run(port);
            }
            process = null;
            return;
        }
        if (playerList) {
            // BUG-TI-01: a real multiplayer connection, where vanilla shows the Player List for a single player.
            try (ServerProcess server = ServerProcess.startFabric(install, dir, mods, port)) {
                use(server);
                connect(port);
                PlayerListScenario.run(ctx, this::setUp, "fabric-dedicated");
                disconnect();
            }
            process = null;
            return;
        }
        FabricTcpScenario at3 = new FabricTcpScenario(this);
        try (ServerProcess first = ServerProcess.startFabric(install, dir, mods, port)) {
            use(first);
            connect(port);
            run("dedicated");
            at3.connected();
            disconnect();
            at3.afterDisconnect(port);
        }
        if (qol && companion) {
            at3.whileStopped(dir);
            try (ServerProcess second = ServerProcess.startFabric(install, dir, mods, port)) {
                use(second);
                at3.afterRestart(port);
            }
        }
        process = null;
    }

    /**
     * SA4: a qualified Paper 26.3 build (273 or 277, {@code -Punified.test.paperBuild}) with the production Unified
     * Server Paper plugin (Shulker Access off by default, enabled by the scenario through the console) and the test-only SA4 fixture plugin.
     */
    private void paperSa4() throws IOException {
        Path dir = Path.of(System.getProperty("unified_server.test.paper.dir"));
        if (!AcceptanceInputs.acceptance()) Files.createDirectories(dir);
        if (!Files.isDirectory(dir) || !ServerProcess.eulaAccepted(dir)) {
            if (AcceptanceInputs.acceptance()) {
                AcceptanceEvidence.blocked("missing PO-accepted eula.txt in the isolated Paper 26.3 fixture");
            }
            LOGGER.warn("[server-runtime] PaperSa4 SKIPPED: {} has no eula=true written by a person", dir);
            return;
        }
        Path paperJar = Path.of(System.getProperty("unified_server.test.paper.server"));
        Path plugin = Path.of(System.getProperty("unified_server.test.paper.plugin"));
        Path fixture = Path.of(System.getProperty("unified_server.test.sa4.fixture"));
        AcceptanceInputs.record("paper-server", paperJar);
        AcceptanceInputs.record("paper-plugin", plugin);
        AcceptanceInputs.record("sa4-fixture-plugin", fixture);
        try (ServerProcess paper = ServerProcess.startPaper(paperJar, dir, plugin, null, List.of(fixture))) {
            check(paper.pid() != ProcessHandle.current().pid(), "the server runs in its own JVM");
            process = paper;
            side = ServerSide.process(paper, false);
            new Sa3TcpScenario(this, true, true).run(paper.port);
        } finally {
            process = null;
        }
    }

    /**
     * SA4 refusal: Paper 26.3 build 276 (not qualified, although 273 and 277 are) with the production plugin and
     * providers.shulker_access on.
     * The plugin and its other providers run; Shulker Access stays off with the reason, and nothing is offered.
     */
    private void paperSa4Unqualified() throws IOException {
        Path dir = Path.of(System.getProperty("unified_server.test.paper.dir"));
        if (!AcceptanceInputs.acceptance()) Files.createDirectories(dir);
        if (!Files.isDirectory(dir) || !ServerProcess.eulaAccepted(dir)) {
            if (AcceptanceInputs.acceptance()) {
                AcceptanceEvidence.blocked("missing PO-accepted eula.txt in the isolated Paper 26.3 fixture");
            }
            return;
        }
        Path paperJar = Path.of(System.getProperty("unified_server.test.sa4.unqualified"));
        Path plugin = Path.of(System.getProperty("unified_server.test.paper.plugin"));
        AcceptanceInputs.record("paper-server", paperJar);
        AcceptanceInputs.record("paper-plugin", plugin);
        // Paperclip's files for this build go to their own cache, never mixed with another build's.
        String cache = System.getProperty("unified_server.test.paper.cache");
        System.setProperty("unified_server.test.paper.cache", System.getProperty("unified_server.test.sa4.unqualifiedCache"));
        try (ServerProcess paper = ServerProcess.startPaper(paperJar, dir, plugin,
                "{\"providers\": {\"shulker_access\": true}}")) {
            process = paper;
            side = ServerSide.process(paper, false);
            String validate = String.join(" ", side.console("unified validate"));
            check(validate.contains("[FAIL] Provider shulker_access") && validate.contains("276"),
                    "the unqualified build is refused with the reason: " + validate);
            check(validate.contains("[PASS] Companion endpoint"), "the plugin keeps running: " + validate);
            connect(paper.port);
            ctx.waitFor(mc -> QolProbe.session() != null, 300);
            ctx.waitTicks(20);
            check(ctx.computeOnClient(mc -> QolProbe.hasCooldownGrant()), "other providers are still offered");
            check(!ctx.computeOnClient(mc -> unified.qol.core.companion.CompanionClient.shulkerAccess()),
                    "Shulker Access is not offered on an unqualified build");
            String name = ctx.computeOnClient(mc -> mc.player.getName().getString());
            String report = String.join(" | ", side.console("unified player " + name));
            check(report.contains("Shulker Access now: unavailable, not attached on this server: Paper 26.3 build 276")
                    && report.contains("Runtime: not attached"),
                    "SA4.1: /unified player names the unqualified runtime: " + report);
            ctx.takeScreenshot("sa4-unqualified");
            disconnect();
        } finally {
            process = null;
            if (cache == null) System.clearProperty("unified_server.test.paper.cache");
            else System.setProperty("unified_server.test.paper.cache", cache);
        }
    }

    private void use(ServerProcess started) {
        check(started.pid() != ProcessHandle.current().pid(), "the server runs in its own JVM");
        LOGGER.info("[server-runtime] Fabric dedicated server process {} (client {})", started.pid(),
                ProcessHandle.current().pid());
        process = started;
        side = ServerSide.process(started, companion);
    }

    /** Joins the dedicated server over loopback TCP through the multiplayer connect screen, like a player. */
    void connect(int port) {
        String address = "127.0.0.1:" + port;
        ctx.runOnClient(mc -> ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address),
                new ServerData("Unified AT3.1", address, ServerData.Type.OTHER), false, null));
        ctx.waitFor(mc -> mc.player != null && mc.level != null, 20 * 120);
        waitForNoScreen(ctx);
        ctx.waitTicks(40);
    }

    /** Fabric's own screen check, not Unified's: this also runs in a client without Unified. It waits 10 s per call. */
    private static void waitForNoScreen(ClientGameTestContext ctx) {
        for (int left = 11; ; left--) {
            try {
                ctx.waitForScreen(null);
                return;
            } catch (AssertionError stillLoading) {
                if (left == 0) {
                    throw stillLoading;
                }
            }
        }
    }

    void disconnect() {
        leaveServer(ctx);
    }

    /**
     * Leaves a remote server as the pause menu's Disconnect button does ({@code Minecraft.disconnectFromWorld}), which
     * closes the network connection; {@code Minecraft.disconnect} alone left it open until the server timed it out or
     * the same player logged in again. Returns on the title screen.
     */
    static void leaveServer(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> unified.test.era.TestEra.disconnect(mc, net.minecraft.network.chat.Component.literal(
                "Unified acceptance: leaving")));
        ctx.waitFor(mc -> mc.level == null && mc.getConnection() == null, 20 * 30);
        ctx.setScreen(TitleScreen::new);
        ctx.waitForScreen(TitleScreen.class);
        ctx.waitTicks(10);
    }

    static int freePort() {
        try (ServerSocket socket = new ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress())) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new AssertionError("no free loopback port", e);
        }
    }

    void setUp() {
        side.command("gamemode creative @a");
        side.command("difficulty peaceful");
        side.command(TestEra.gameRule("random_tick_speed", 0));
        side.command("fill -3 99 -3 3 99 7 stone");
        side.command("fill -3 100 -3 3 103 7 air");
        // Eye height 1.62: yaw 0 faces south; pitch 29 aims at the centre of the block two metres ahead.
        side.command("tp @a 0.5 100 0.5 0 29");
    }

    private void run(String where) {
        setUp();
        ctx.waitTicks(40); // longer than the channel announcement and handshake take
        coolingSpawner(36_000);

        // SC8: in singleplayer Unified Client alone answers through the integrated server's host.
        boolean host = qol && !companion && where.equals("singleplayer");
        if (qol && (companion || host)) {
            check(ctx.computeOnClient(mc -> QolProbe.session()) != null, where + ": negotiated");
            if (companion) {
                check(side.sessions() == 1, where + ": one server session");
                if (qol && where.equals("singleplayer")) {
                    check(server.computeOnServer(s -> QolProbe.hostSessions()) == -1,
                            where + ": no local host while Unified Server Fabric serves the world");
                }
            } else {
                check(server.computeOnServer(s -> QolProbe.hostSessions()) == 1, where + ": one host session");
                AdminProtocolScenario.host(ctx, where); // SC9.2: the host offers INFO only
                ServerSettingsUiScenario.host(ctx, where); // SC9.3
            }
            int seconds = waitForExact(where);
            check(seconds > 29 * 60 && seconds <= 30 * 60, where + ": 30 minutes left, was " + seconds + " s");
            expectLine("State: Cooling down", where);
            if (companion) {
                long queriesBefore = side.queries();
                ctx.waitTicks(60);
                long queries = side.queries() - queriesBefore;
                check(queries == 0, where + ": no repeated queries while the answer is fresh, sent " + queries);
            }

            // The spawner changes: the old exact value must not be shown for the new cooldown.
            side.command("setblock 0 100 2 trial_spawner[trial_spawner_state=waiting_for_players]");
            check(waitUntil(l -> l.stream().noneMatch(x -> x.startsWith("Cooldown")), 100),
                    where + ": no cooldown line when idle, " + lines());
            coolingSpawner(1_200);
            int newSeconds = waitForExact(where);
            check(newSeconds <= 60, where + ": the new, shorter cooldown, was " + newSeconds + " s");
            LOGGER.info("[server-runtime] {}: exact cooldown shown; lines {}", where, lines());
            shulker(where, where.equals("singleplayer"));
        } else if (qol) {
            ctx.waitTicks(20);
            check(ctx.computeOnClient(mc -> QolProbe.session()) == null, where + ": no session without companion");
            expectLine("State: Cooling down", where);
            check(lines().stream().noneMatch(l -> l.matches(".*[0-9].*")), where + ": no time without companion");
            shulker(where, false);
        } else {
            ctx.waitTicks(20);
            check(side.sessions() == 0, where + ": a client without QoL never negotiates");
            check(side.queries() == 0, where + ": and never queries");
        }
        side.command("setblock 0 100 2 air");
        ctx.takeScreenshot("server-runtime-" + where);
    }

    /**
     * SC8: a placed Shulker Box. Answered in singleplayer (the host is always answered, by the client's own host or by
     * Unified Server Fabric); on the dedicated server the default policy file keeps the provider off.
     */
    void shulker(String where, boolean answered) {
        side.command("setblock 0 100 2 air");
        side.command("setblock 0 100 2 shulker_box{Items:[{Slot:0b,id:\"minecraft:dirt\",count:2},"
                + "{Slot:4b,id:\"minecraft:stone\",count:1}]}");
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> QolProbe.hasShulkerGrant()) == answered,
                where + ": Shulker summary granted " + answered);
        if (answered) {
            for (int i = 0; i < 100 && !lines().contains("Contents: 2/27 slots · 3 items"); i++) {
                ctx.waitTicks(1);
            }
            expectLine("Contents: 2/27 slots · 3 items", where);
        } else {
            ctx.waitTicks(20);
            check(lines().stream().noneMatch(l -> l.startsWith("Contents")), where + ": no summary, never opened");
        }
    }

    /** A trial spawner in the cooldown state ending {@code ticks} from now; the time is set through its own NBT. */
    void coolingSpawner(long ticks) {
        long now = side.gameTime();
        side.command("setblock 0 100 2 air");
        if (qol) {
            // Let the client see the air first: a new target, so no earlier answer stands in for the new spawner
            // until its revalidation (a same-tick replacement looks like the same target to the client).
            for (int i = 0; i < 100 && lines().stream().anyMatch(l -> l.startsWith("State:")); i++) {
                ctx.waitTicks(1);
            }
        }
        side.command("setblock 0 100 2 trial_spawner[trial_spawner_state=cooldown]{cooldown_ends_at:"
                + (now + ticks) + "L}");
        ctx.waitTicks(3);
    }

    int waitForExact(String where) {
        return waitForExact(where, 200);
    }

    /** Longer waits for cases where only the client's revalidation (10 s TTL plus grace) can bring the new answer. */
    int waitForExact(String where, int ticks) {
        for (int i = 0; i < ticks; i++) {
            for (String line : lines()) {
                var m = EXACT.matcher(line);
                if (m.matches()) {
                    return Integer.parseInt(m.group(1)) * 60 + Integer.parseInt(m.group(2));
                }
            }
            ctx.waitTicks(1);
        }
        throw new AssertionError(where + ": no exact cooldown line in " + lines());
    }

    /** Polls the drawn Target Info lines until {@code condition} holds (the server may be across a real socket). */
    boolean waitUntil(java.util.function.Predicate<List<String>> condition, int ticks) {
        for (int i = 0; i < ticks; i++) {
            if (condition.test(lines())) {
                return true;
            }
            ctx.waitTicks(1);
        }
        return condition.test(lines());
    }

    boolean waitForLine(String prefix, int ticks) {
        for (int i = 0; i < ticks; i++) {
            if (lines().stream().anyMatch(l -> l.startsWith(prefix))) {
                return true;
            }
            ctx.waitTicks(1);
        }
        return false;
    }

    void expectLine(String text, String where) {
        List<String> lines = lines();
        check(lines.contains(text), where + ": line \"" + text + "\" in " + lines);
    }

    List<String> lines() {
        return ctx.computeOnClient(mc -> QolProbe.lines());
    }

    static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
