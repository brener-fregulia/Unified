package unified.server.runtimetest;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.level.block.Blocks;
import unified.optimizations.core.Optimizations;
import unified.optimizations.fastquit.PendingSaves;
import unified.test.era.TestEra;

/**
 * FastQuit (FQ-07) and Fast IP Ping (FIP-05) against a dedicated server in its own JVM, with the packaged client: the
 * checks of AT3-FABRIC-MULTIPLAYER, whose server runs inside the game and which Fabric's game-test module cannot start
 * before Minecraft 1.21.2 (BL-MP1). Status pings by IPv4 literal and host name, with and without Fast IP Ping, counted
 * by the test-only resolver on the boot class path; then leaving and rejoining with FastQuit on: no local save is
 * tracked or awaited, and the server keeps the world.
 */
final class QuitPingScenario {
    private static final String FAST_IP_PING = "fast_ip_ping";
    private static final String FAST_QUIT = "fast_quit";
    private static final String MOTD = "Unified AT3.1 Fabric";
    private static final BlockPos MARK = new BlockPos(0, 120, 0);

    private final ServerRuntimeGameTest test;
    private final ClientGameTestContext ctx;
    private final ServerProcess server;

    QuitPingScenario(ServerRuntimeGameTest test, ServerProcess server) {
        this.test = test;
        this.ctx = test.ctx;
        this.server = server;
    }

    void run(int port) {
        check(Optimizations.isActive(FAST_IP_PING), "Fast IP Ping on by default");
        Result literal = ping("127.0.0.1:" + port);
        check(literal.ok && literal.detail.contains(MOTD), "IPv4 ping: " + literal);
        check(literal.reverse == 0, "IPv4 literal: no reverse lookup: " + literal);
        Result host = ping("localhost:" + port);
        check(host.ok && host.reverse == 0, "host name ping: " + host);
        check(Optimizations.setEnabled(FAST_IP_PING, false) == null, "Fast IP Ping off");
        Result vanilla = ping("127.0.0.1:" + port);
        check(vanilla.ok && vanilla.reverse >= 1, "vanilla looks the literal up in reverse: " + vanilla);
        check(Optimizations.setEnabled(FAST_IP_PING, true) == null, "Fast IP Ping on again");

        check(Optimizations.setEnabled(FAST_QUIT, true) == null, "FastQuit on");
        int tracked = PendingSaves.getTrackedCount();
        test.connect(port);
        server.runChecked("setblock 0 120 0 minecraft:gold_block");
        ctx.waitFor(QuitPingScenario::marked, 200);
        ctx.takeScreenshot("fastquit-dedicated-joined");
        test.disconnect();
        check(PendingSaves.getTrackedCount() == tracked && !PendingSaves.hasPending(),
                "leaving a remote server tracks no local save");
        test.connect(port);
        ctx.waitFor(QuitPingScenario::marked, 200);
        test.disconnect();
        check(PendingSaves.getTrackedCount() == tracked && !PendingSaves.hasPending(),
                "rejoining and leaving: still nothing tracked");
    }

    private static boolean marked(Minecraft mc) {
        return mc.level != null && mc.level.getBlockState(MARK).getBlock() == Blocks.GOLD_BLOCK;
    }

    private record Result(boolean ok, String detail, int reverse) {
    }

    /** One server-list ping, as the multiplayer screen does it: resolve and connect off-thread, tick on-thread. */
    private Result ping(String address) {
        AtomicInteger reverse = reverseLookups();
        reverse.set(0);
        ServerData data = new ServerData("test", address, ServerData.Type.OTHER);
        ServerStatusPinger pinger = new ServerStatusPinger();
        AtomicBoolean answered = new AtomicBoolean();
        AtomicReference<String> failure = new AtomicReference<>();
        new Thread(() -> {
            try {
                TestEra.ping(pinger, data, () -> answered.set(true));
            } catch (Exception e) {
                failure.set(e.toString());
            }
        }, "test pinger").start();
        ctx.waitFor(mc -> {
            pinger.tick();
            return answered.get() || failure.get() != null || failed(data);
        }, 400);
        ctx.runOnClient(mc -> pinger.removeAll());
        Result result = new Result(answered.get(),
                failure.get() != null ? failure.get() : data.motd == null ? "" : data.motd.getString(), reverse.get());
        ServerRuntimeGameTest.LOGGER.info("[server-runtime] ping {} -> {}", address, result);
        return result;
    }

    private static boolean failed(ServerData data) {
        Component motd = data.motd;
        return motd != null && motd.getContents() instanceof TranslatableContents text
                && text.getKey().startsWith("multiplayer.status.cannot");
    }

    /** The counter of the DNS probe (client/fabric, dnsprobe), shared through the system properties of the JVM. */
    private static AtomicInteger reverseLookups() {
        check(System.getProperties().get("unified_optimizations.test.dns.forward") instanceof AtomicInteger,
                "the JDK uses the counting resolver");
        return (AtomicInteger) System.getProperties().computeIfAbsent("unified_optimizations.test.dns.reverse",
                key -> new AtomicInteger());
    }

    private static void check(boolean ok, String message) {
        ServerRuntimeGameTest.check(ok, message);
    }
}
