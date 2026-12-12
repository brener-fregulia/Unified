package unified.server.runtimetest;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.util.List;
import java.util.Properties;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.TitleScreen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.test.acceptance.AcceptanceEvidence;

/**
 * Runtime checks for SC2 with the real production JARs (docs/architecture/unified-server-companion.md §8). Scenario
 * from {@code unified_server.test.scenario}: Companion (QoL and Unified Server Fabric), QolOnly, ServerOnly, and since
 * SC4 Paper and PaperNoQol ({@link PaperScenario}: a real Paper server with Unified Server Paper). Each
 * scenario runs a singleplayer world (integrated server; in-memory connection) and an in-process dedicated server that
 * the client joins over a real local network connection. QoL and companion classes are touched only through
 * {@link QolProbe} and {@link CompanionProbe}, and only when that mod is installed.
 *
 * <p>AT3 (docs/architecture/autonomous-acceptance.md): under the acceptance runner ({@code unified.acceptance.case})
 * {@code unified_server.test.network} selects the integrated or the dedicated part, a missing PO-accepted EULA is
 * BLOCKED instead of a silent skip, the dedicated server binds a free loopback port, and the dedicated Companion,
 * QolOnly and ServerOnly parts add the {@link FabricTcpScenario} checks. LanHost and LanGuest run {@link LanScenario}.
 */
public final class ServerRuntimeGameTest implements FabricClientGameTest {
    static final Logger LOGGER = LoggerFactory.getLogger("unified_server_runtime_test");
    private static final String PROTOCOL = "io_github_brener_fregulia_protocol";
    private static final String CORE = "unified_server_common";
    static final Pattern EXACT = Pattern.compile("Cooldown ends in (\\d+):(\\d\\d)");

    ClientGameTestContext ctx;
    TestServerContext server;
    boolean qol;
    boolean companion;

    @Override
    public void runTest(ClientGameTestContext context) {
        ctx = context;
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
        if (scenario.startsWith("Paper")) {
            // SC4: a real Paper server in its own process; the client has no Fabric server companion.
            check(!companion, "no Fabric companion in a Paper scenario");
            check(qol == !scenario.equals("PaperNoQol"), "QoL installed: " + qol);
            ctx.waitForScreen(TitleScreen.class);
            boolean ran;
            try {
                ran = new PaperScenario(ctx, qol).run(scenario);
            } catch (Exception e) {
                throw new AssertionError(scenario + " failed", e);
            }
            LOGGER.info("[server-runtime] {} {}", scenario, ran ? "passed" : "BLOCKED (not run)");
            if (!ran && AcceptanceInputs.acceptance()) {
                AcceptanceEvidence.blocked("missing PO-accepted eula.txt in the isolated Paper 26.3 fixture");
            }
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

        if (!network.equals("dedicated")) {
            try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
                server = world.getServer();
                run("singleplayer", world.getConnection());
                if (AcceptanceInputs.acceptance() && companion) {
                    new FabricTcpScenario(this).integratedDiagnostics();
                }
            }
        }
        if (!network.equals("integrated")) {
            if (eulaAccepted()) {
                dedicated(scenario);
            } else if (AcceptanceInputs.acceptance()) {
                AcceptanceEvidence.blocked("missing PO-accepted eula.txt in the isolated Fabric 26.3 fixture");
            } else {
                // The test never accepts the Minecraft EULA on anyone's behalf; the person running it does.
                LOGGER.warn("[server-runtime] {}: dedicated-server (real network) part SKIPPED: eula.txt in {} does"
                        + " not say eula=true", scenario, FabricLoader.getInstance().getGameDir());
            }
        }
        if (qol) {
            ctx.waitTicks(5);
            check(ctx.computeOnClient(mc -> QolProbe.session()) == null, "no session after leaving");
        }
        LOGGER.info("[server-runtime] {} passed", scenario);
    }

    private void dedicated(String scenario) {
        Properties properties = loopback();
        FabricTcpScenario at3 = new FabricTcpScenario(this);
        try (TestDedicatedServerContext dedicated = ctx.worldBuilder().createServer(properties)) {
            server = dedicated;
            try (TestDedicatedServerConnection connection = dedicated.connect()) {
                run("dedicated", connection);
                if (AcceptanceInputs.acceptance()) {
                    at3.connected();
                }
            }
            if (AcceptanceInputs.acceptance()) {
                at3.afterDisconnect(dedicated);
            }
        }
        if (AcceptanceInputs.acceptance() && qol && companion) {
            // Server restart in the same fixture: the persisted world and configuration, a fresh companion.
            try (TestDedicatedServerContext restarted = ctx.worldBuilder().createServer(properties)) {
                server = restarted;
                at3.afterRestart(restarted);
            }
        }
    }

    /**
     * The dedicated server's properties: loopback only, on a free port, never the default 25565 a personal server may
     * use. Fabric adds online-mode=false and whitelists this client.
     */
    static Properties loopback() {
        Properties properties = new Properties();
        properties.setProperty("server-ip", "127.0.0.1");
        properties.setProperty("server-port", String.valueOf(freePort()));
        properties.setProperty("motd", "Unified AT3 acceptance");
        properties.setProperty("enable-query", "false");
        properties.setProperty("enable-rcon", "false");
        properties.setProperty("level-type", "minecraft:flat");
        properties.setProperty("generate-structures", "false");
        properties.setProperty("spawn-monsters", "false");
        properties.setProperty("view-distance", "4");
        properties.setProperty("simulation-distance", "4");
        return properties;
    }

    static int freePort() {
        try (ServerSocket socket = new ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress())) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new AssertionError("no free loopback port", e);
        }
    }

    private static boolean eulaAccepted() {
        try {
            return Files.readString(FabricLoader.getInstance().getGameDir().resolve("eula.txt"))
                    .lines().anyMatch(l -> l.strip().equals("eula=true"));
        } catch (IOException e) {
            return false;
        }
    }

    void setUp() {
        server.runCommand("gamemode creative @a");
        server.runCommand("difficulty peaceful");
        server.runCommand("gamerule randomTickSpeed 0");
        server.runCommand("fill -3 99 -3 3 99 7 stone");
        server.runCommand("fill -3 100 -3 3 103 7 air");
        // Eye height 1.62: yaw 0 faces south; pitch 29 aims at the centre of the block two metres ahead.
        server.runCommand("tp @a 0.5 100 0.5 0 29");
    }

    private void run(String where, TestServerConnection connection) {
        connection.waitForChunksRender();
        setUp();
        ctx.waitTicks(40); // longer than the channel announcement and handshake take
        coolingSpawner(36_000);

        // SC8: in singleplayer Unified Client alone answers through the integrated server's host.
        boolean host = qol && !companion && where.equals("singleplayer");
        if (qol && (companion || host)) {
            check(ctx.computeOnClient(mc -> QolProbe.session()) != null, where + ": negotiated");
            if (companion) {
                check(server.computeOnServer(s -> CompanionProbe.sessions()) == 1, where + ": one server session");
                if (qol && where.equals("singleplayer")) {
                    check(server.computeOnServer(s -> QolProbe.hostSessions()) == -1,
                            where + ": no local host while Unified Server Fabric serves the world");
                }
            } else {
                check(server.computeOnServer(s -> QolProbe.hostSessions()) == 1, where + ": one host session");
            }
            int seconds = waitForExact(where);
            check(seconds > 29 * 60 && seconds <= 30 * 60, where + ": 30 minutes left, was " + seconds + " s");
            expectLine("State: Cooling down", where);
            if (companion) {
                long queriesBefore = server.computeOnServer(s -> CompanionProbe.queries());
                ctx.waitTicks(60);
                long queries = server.computeOnServer(s -> CompanionProbe.queries()) - queriesBefore;
                check(queries == 0, where + ": no repeated queries while the answer is fresh, sent " + queries);
            }

            // The spawner changes: the old exact value must not be shown for the new cooldown.
            server.runCommand("setblock 0 100 2 trial_spawner[trial_spawner_state=waiting_for_players]");
            ctx.waitTicks(3);
            check(lines().stream().noneMatch(l -> l.startsWith("Cooldown")), where + ": no cooldown line when idle");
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
            check(server.computeOnServer(s -> CompanionProbe.sessions()) == 0,
                    where + ": a client without QoL never negotiates");
            check(server.computeOnServer(s -> CompanionProbe.queries()) == 0, where + ": and never queries");
        }
        server.runCommand("setblock 0 100 2 air");
        ctx.takeScreenshot("server-runtime-" + where);
    }

    /**
     * SC8: a placed Shulker Box. Answered in singleplayer (the host is always answered, by the client's own host or by
     * Unified Server Fabric); on the dedicated server the default policy file keeps the provider off.
     */
    void shulker(String where, boolean answered) {
        server.runCommand("setblock 0 100 2 air");
        server.runCommand("setblock 0 100 2 shulker_box{Items:[{Slot:0b,id:\"minecraft:dirt\",count:2},"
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
        long now = server.computeOnServer(s -> s.overworld().getGameTime());
        server.runCommand("setblock 0 100 2 air");
        server.runCommand("setblock 0 100 2 trial_spawner[trial_spawner_state=cooldown]{cooldown_ends_at:"
                + (now + ticks) + "L}");
        ctx.waitTicks(3);
    }

    int waitForExact(String where) {
        for (int i = 0; i < 200; i++) {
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
