package unified.server.runtimetest;

import static unified.server.runtimetest.ServerRuntimeGameTest.LOGGER;
import static unified.server.runtimetest.ServerRuntimeGameTest.check;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.server.MinecraftServer;

/**
 * AT3 SC8-03: two Unified Client processes. The host opens a new world to LAN on a loopback port; the guest joins it
 * over TCP. The host sees the authoritative Shulker summary and exact cooldown from its integrated host; the guest is
 * never offered the companion, sees client-only lines and, after opening the box through the real use key, the
 * last-seen contents. The processes step through files in the runner's shared directory
 * ({@code UNIFIED_ACCEPTANCE_SHARED}); either side writes {@code failed} so the other stops waiting.
 */
final class LanScenario {
    private static final int WAIT_TICKS = 20 * 240;

    private final ServerRuntimeGameTest test;
    private final ClientGameTestContext ctx;
    private final boolean host;
    private final Path shared = Path.of(System.getenv().getOrDefault("UNIFIED_ACCEPTANCE_SHARED",
            System.getProperty("java.io.tmpdir")));

    LanScenario(ServerRuntimeGameTest test, boolean host) {
        this.test = test;
        this.ctx = test.ctx;
        this.host = host;
    }

    void run() {
        try {
            if (host) {
                host();
            } else {
                guest();
            }
        } catch (RuntimeException | AssertionError failure) {
            signal("failed");
            throw failure;
        }
    }

    private void host() {
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            test.server = world.getServer();
            test.side = ServerSide.inProcess(test.server, test.companion);
            world.getConnection().waitForChunksRender();
            int port = ServerRuntimeGameTest.freePort();
            test.server.runOnServer(s -> {
                // Development accounts are offline: the LAN guest cannot be verified with Mojang, and the test
                // reaches no external service.
                s.setUsesAuthentication(false);
                check(((net.minecraft.client.server.IntegratedServer) s).publishServer(
                        MinecraftServer.MultiplayerScope.LAN, port), "opened to LAN");
            });
            signal("port", String.valueOf(port));
            await("joined");
            String guest = read("joined");
            test.setUp();
            test.server.runCommand("tp " + guest + " 0.5 100 4.5 180 29");
            ctx.waitTicks(40);
            check(test.server.computeOnServer(s -> s.getPlayerCount()) == 2, "host and guest online");
            check(test.server.computeOnServer(s -> QolProbe.hostSessions()) == 1, "host session only");
            check(ctx.computeOnClient(mc -> QolProbe.session()) != null, "host: negotiated");

            test.server.runCommand("setblock 0 100 2 shulker_box{Items:[{Slot:0b,id:\"minecraft:dirt\",count:2},"
                    + "{Slot:4b,id:\"minecraft:stone\",count:1}]}");
            signal("box");
            check(test.waitForLine("Contents: 2/27 slots · 3 items", 200), "host: authoritative summary "
                    + test.lines());
            await("guest-box");

            test.coolingSpawner(36_000);
            signal("spawner");
            int seconds = test.waitForExact("host");
            check(seconds > 29 * 60 && seconds <= 30 * 60, "host: exact cooldown, was " + seconds);
            ctx.takeScreenshot("at3-lan-host");
            await("guest-spawner");

            test.server.runCommand("setblock 0 100 2 shulker_box{Items:[{Slot:0b,id:\"minecraft:dirt\",count:16}]}");
            signal("box2");
            await("guest-done");
            for (int i = 0; i < 60 && test.server.computeOnServer(s -> s.getPlayerCount()) != 1; i++) {
                ctx.waitTicks(10);
            }
            check(test.server.computeOnServer(s -> s.getPlayerCount()) == 1, "the guest left");
            check(test.server.computeOnServer(s -> QolProbe.hostSessions()) == 1, "host session kept");
        }
        signal("host-done");
    }

    private void guest() {
        String address = "127.0.0.1:" + read(await("port"));
        ctx.runOnClient(mc -> ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address),
                new ServerData("Unified AT3 LAN", address, ServerData.Type.LAN), false, null));
        ctx.waitFor(mc -> mc.player != null && mc.level != null && mc.gui.screen() == null, 20 * 120);
        signal("joined", ctx.computeOnClient(mc -> mc.getUser().getName()));

        await("box");
        ctx.waitTicks(60);
        check(ctx.computeOnClient(mc -> QolProbe.session()) == null, "guest: never offered the companion");
        check(!ctx.computeOnClient(mc -> QolProbe.hasShulkerGrant()), "guest: no Shulker grant");
        check(test.lines().stream().noneMatch(l -> l.startsWith("Contents")), "guest: no summary " + test.lines());
        signal("guest-box");

        await("spawner");
        check(test.waitForLine("State: Cooling down", 200), "guest: client-only state " + test.lines());
        ctx.waitTicks(40);
        check(test.lines().stream().noneMatch(l -> l.matches(".*[0-9].*")), "guest: no time " + test.lines());
        ctx.takeScreenshot("at3-lan-guest");
        signal("guest-spawner");

        await("box2");
        ctx.waitTicks(20);
        FabricTcpScenario.openAndCloseTarget(ctx);
        check(test.waitForLine("Contents as last seen", 100), "guest: last seen " + test.lines());
        ServerRuntimeGameTest.leaveServer(ctx);
        signal("guest-done");
        await("host-done");
        LOGGER.info("[server-runtime] LAN guest finished");
    }

    private void signal(String name) {
        signal(name, "");
    }

    private void signal(String name, String value) {
        try {
            Path temporary = shared.resolve(name + (host ? ".host" : ".guest") + ".tmp");
            Files.writeString(temporary, value);
            Files.move(temporary, shared.resolve(name), StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new AssertionError("LAN coordination file " + name, e);
        }
    }

    /** Waits on the game-test thread (the game keeps ticking) for the other process's step. */
    private String await(String name) {
        for (int i = 0; i < WAIT_TICKS; i += 10) {
            if (Files.exists(shared.resolve("failed"))) {
                throw new AssertionError("the other LAN process failed before " + name);
            }
            if (Files.exists(shared.resolve(name))) {
                return name;
            }
            ctx.waitTicks(10);
        }
        throw new AssertionError("timed out waiting for LAN step " + name);
    }

    private String read(String name) {
        try {
            return Files.readString(shared.resolve(name)).strip();
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }
}
