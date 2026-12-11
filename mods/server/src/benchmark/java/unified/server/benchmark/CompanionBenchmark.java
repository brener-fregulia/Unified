package unified.server.benchmark;

import com.mojang.authlib.GameProfile;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.function.IntConsumer;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.protocol.NamespacedId;
import unified.protocol.Revision;
import unified.protocol.Target;
import unified.protocol.message.CapabilityQuery;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.Message;
import unified.protocol.message.Status;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.CompanionEndpoint;
import unified.server.common.CompanionServer;

/**
 * SC3 benchmark of Unified Server Fabric (docs/architecture/unified-server-companion.md §9). SIMULATED LOAD: frames
 * go straight into {@link CompanionServer#receive} on the server thread from Fabric fake players. Fabric networking,
 * packet decoding, Netty and real clients are not involved, and fake players are not ticked, so "connected players"
 * here cost the server nothing besides what the companion does for them. Results are written as Markdown to the file
 * named by {@code unified_server.benchmark.report}; the numbers belong to the machine and JVM that produced them.
 */
public class CompanionBenchmark {
    static final Logger LOGGER = LoggerFactory.getLogger("unified_server_benchmark");
    private static final com.sun.management.ThreadMXBean THREADS =
            (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
    /** Estimated bytes a play-phase custom payload adds around a frame: length, compression marker, id, channel. */
    static final int WIRE_OVERHEAD = 1 + 1 + 1 + 1 + "unified:companion".length();
    private static final CompanionConfig WIDE = new CompanionConfig(true, true, false, 20, 64, 256, 5_000, false);

    private static volatile Stats tickTarget;
    private static volatile long tickStart;
    private static boolean tickHooks;
    /**
     * A game-test server ticks as fast as it can; the benchmark paces it to 20 ticks per second (as a normal server
     * does) so that per-player rates in real time match the scenario. The wait happens before a tick's measured start.
     */
    private static volatile boolean pace;
    private static long nextTickAt;

    @GameTest(maxTicks = 40_000)
    public void benchmark(GameTestHelper h) {
        if (!tickHooks) {
            tickHooks = true;
            ServerTickEvents.START_SERVER_TICK.register(s -> {
                if (pace) {
                    long wait;
                    while ((wait = nextTickAt - System.nanoTime()) > 0) {
                        if (wait > 2_000_000L) {
                            java.util.concurrent.locks.LockSupport.parkNanos(wait - 2_000_000L);
                        } else {
                            Thread.onSpinWait();
                        }
                    }
                }
                tickStart = System.nanoTime();
                nextTickAt = tickStart + 50_000_000L;
            });
            ServerTickEvents.END_SERVER_TICK.register(s -> {
                Stats target = tickTarget;
                if (target != null) {
                    long spent = System.nanoTime() - tickStart;
                    target.serverTick.add(spent);
                    if (spent > target.worstServerTick) {
                        target.worstServerTick = spent;
                        target.worstServerAt = now();
                    }
                }
            });
        }
        Run run = new Run(h);
        pace = true;
        h.onEachTick(run::tick);
        h.succeedWhen(() -> h.assertTrue(run.done, "benchmark still running"));
    }

    static String now() {
        return java.time.LocalTime.now().toString();
    }

    static long[] gc() {
        long count = 0, millis = 0;
        for (var bean : ManagementFactory.getGarbageCollectorMXBeans()) {
            count += Math.max(0, bean.getCollectionCount());
            millis += Math.max(0, bean.getCollectionTime());
        }
        return new long[] {count, millis};
    }

    /** A growable list of longs with percentiles. */
    static final class Samples {
        long[] values = new long[4096];
        int size;

        void add(long value) {
            if (size == values.length) {
                values = Arrays.copyOf(values, size * 2);
            }
            values[size++] = value;
        }

        long[] sorted() {
            long[] copy = Arrays.copyOf(values, size);
            Arrays.sort(copy);
            return copy;
        }

        static long pct(long[] sorted, double q) {
            return sorted.length == 0 ? 0 : sorted[Math.max(0, (int) Math.ceil(q * sorted.length) - 1)];
        }

        double mean() {
            long sum = 0;
            for (int i = 0; i < size; i++) {
                sum += values[i];
            }
            return size == 0 ? 0 : sum / (double) size;
        }
    }

    /** Everything measured in one phase. */
    static final class Stats {
        final String name;
        final Samples query = new Samples();
        final Samples companionTick = new Samples();
        final Samples serverTick = new Samples();
        long frames, bytesIn, replies, bytesOut, allocated, framesAllocMeasured;
        long ok, notModified, unavailable, unsupported, busy, failure, welcome, other;
        /** Allocation split: frames that got a reply, frames that got none (dropped, ignored, BYE). */
        long allocReplied, repliedFrames, allocSilent, silentFrames;
        /** From the companion's own counters: dropped unread in a quiet window, ignored, malformed, decoded queries. */
        long dropped, ignored, malformed, decodedQueries;
        long gcCount, gcMillis;
        long worstCompanionTick, worstServerTick;
        String worstCompanionAt = "-", worstServerAt = "-";
        int ticks;
        int sessionsAtEnd;

        Stats(String name) {
            this.name = name;
        }
    }

    /** One phase: {@code begin} runs on the phase's first tick (not measured), {@code tick} on each measured tick. */
    record Phase(String name, int ticks, Runnable begin, IntConsumer tick, Runnable end) {
    }

    static final class Run {
        final GameTestHelper h;
        final ServerLevel level;
        final MinecraftServer server;
        final BlockPos center;
        final List<BlockPos> spawners = new ArrayList<>();
        final List<FakePlayer> players = new ArrayList<>();
        final List<byte[]> fresh = new ArrayList<>();
        final List<byte[]> known = new ArrayList<>();
        byte[] unloaded;
        final List<Stats> results = new ArrayList<>();
        final StringBuilder notes = new StringBuilder();
        final List<Phase> phases = new ArrayList<>();
        final SplittableRandom random = new SplittableRandom(0x5C3L);
        CompanionServer companion;
        CompanionServer startCompanion;
        CompanionEndpoint.Stats startStats;
        long[] startGc = {0, 0};
        Stats current;
        int phase = -1;
        int phaseTick;
        long tickNanos;
        byte[] reply;
        boolean done;
        boolean bigWorld;

        Run(GameTestHelper h) {
            this.h = h;
            this.level = h.getLevel();
            this.server = level.getServer();
            this.center = h.absolutePos(new BlockPos(2, 2, 2));
            plan();
        }

        // ---- set-up ------------------------------------------------------------------------------------------

        void command(String command) {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                    command);
        }

        static String coolingSpawnerNbt(long endsAt) {
            return "trial_spawner[trial_spawner_state=cooldown]{cooldown_ends_at:" + endsAt + "L}";
        }

        void placeSpawners() {
            long endsAt = level.getGameTime() + 1_000_000L;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockPos pos = center.offset(dx * 2, 0, dz * 2);
                    command("setblock " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + " "
                            + coolingSpawnerNbt(endsAt));
                    spawners.add(pos);
                }
            }
            String dimension = level.dimension().identifier().toString();
            for (BlockPos pos : spawners) {
                fresh.add(queryFrame(dimension, pos, Revision.NONE));
            }
            BlockPos far = center.offset(160_000, 0, 160_000);
            unloaded = queryFrame(dimension, far, Revision.NONE);
        }

        static byte[] queryFrame(String dimension, BlockPos pos, Revision revision) {
            return Codec.encode(new Message.Query(1, NamespacedId.parse(dimension),
                    new Target.Block(pos.getX(), pos.getY(), pos.getZ(), NamespacedId.parse("minecraft:trial_spawner")),
                    List.of(new CapabilityQuery(0, revision))), Direction.SERVERBOUND);
        }

        FakePlayer player(int index) {
            while (players.size() <= index) {
                String name = "bench-" + players.size();
                FakePlayer player = FakePlayer.get(level,
                        new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name));
                player.setPos(center.getX() + 0.5, center.getY() + 1, center.getZ() + 0.5);
                players.add(player);
            }
            return players.get(index);
        }

        static final byte[] HELLO = Codec.encode(new Message.Hello(1, 1), Direction.SERVERBOUND);

        void negotiate(int count) {
            for (int p = 0; p < count; p++) {
                companion.receive(player(p), HELLO, bytes -> { });
            }
        }

        // ---- measurement -------------------------------------------------------------------------------------

        /** Sends one frame and records its server-thread time, allocation and reply. */
        void send(FakePlayer player, byte[] frame, boolean isQuery) {
            reply = null;
            long a0 = THREADS.getCurrentThreadAllocatedBytes();
            long t0 = System.nanoTime();
            companion.receive(player, frame, bytes -> reply = bytes);
            long dt = System.nanoTime() - t0;
            long allocated = THREADS.getCurrentThreadAllocatedBytes() - a0;
            Stats s = current;
            tickNanos += dt;
            s.frames++;
            s.bytesIn += frame.length;
            s.allocated += allocated;
            s.framesAllocMeasured++;
            if (isQuery) {
                s.query.add(dt);
            }
            if (reply != null) {
                s.allocReplied += allocated;
                s.repliedFrames++;
            } else {
                s.allocSilent += allocated;
                s.silentFrames++;
            }
            if (reply != null) {
                s.replies++;
                s.bytesOut += reply.length;
                switch (Codec.decode(reply, Direction.CLIENTBOUND)) {
                    case Message.Result r -> {
                        Status status = r.answers().getFirst().status();
                        switch (status) {
                            case OK -> s.ok++;
                            case NOT_MODIFIED -> s.notModified++;
                            case UNAVAILABLE -> s.unavailable++;
                            default -> s.unsupported++;
                        }
                    }
                    case Message.Busy b -> s.busy++;
                    case Message.Failure f -> s.failure++;
                    case Message.Welcome w -> s.welcome++;
                    default -> s.other++;
                }
            }
        }

        /** Participant {@code p} asks at 4 requests per second (every fifth tick), staggered. */
        static boolean due(int tick, int p) {
            return (tick + p) % 5 == 0;
        }

        // ---- phases ------------------------------------------------------------------------------------------

        void phase(String name, int ticks, Runnable begin, IntConsumer tick) {
            phases.add(new Phase(name, ticks, begin, tick, () -> { }));
        }

        void defaults(int sessions) {
            companion = new CompanionServer(server, CompanionConfig.defaults(), LOGGER);
            negotiate(sessions);
        }

        void plan() {
            int n = 300; // 15 s at 20 ticks per second
            // A fresh companion every 20 queries, so no time budget refuses any of them while the JIT is cold.
            phase("cold: first 200 queries in this JVM (one tick, wide limits)", 1, this::placeSpawners, t -> {
                for (int i = 0; i < 200; i++) {
                    if (i % 20 == 0) {
                        companion = new CompanionServer(server, WIDE, LOGGER);
                        negotiate(4);
                    }
                    send(player(i % 4), fresh.get(i % fresh.size()), true);
                }
            });
            phase("warm-up (not reported)", 10, () -> { }, t -> {
                for (int c = 0; c < 8; c++) {
                    companion = new CompanionServer(server, WIDE, LOGGER);
                    negotiate(4);
                    for (int i = 0; i < 256; i++) {
                        send(player(i % 4), i % 3 == 0 ? unloaded : fresh.get(i % fresh.size()), true);
                    }
                }
            });
            phase("idle server, companion has no sessions", n, () -> {
                companion = new CompanionServer(server, CompanionConfig.defaults(), LOGGER);
                player(99);
            }, t -> { });
            phase("100 players present, none participating", n, () -> defaults(0), t -> { });
            for (int participants : new int[] {1, 10, 30}) {
                phase(participants + " participating, 4 req/s each, one target", n, () -> defaults(participants),
                        t -> {
                            for (int p = 0; p < participants; p++) {
                                if (due(t, p)) {
                                    send(player(p), fresh.get(4), true);
                                }
                            }
                        });
            }
            phase("100 sessions, 10 participating at 4 req/s", n, () -> defaults(100), t -> {
                for (int p = 0; p < 10; p++) {
                    if (due(t, p)) {
                        send(player(p), fresh.get(4), true);
                    }
                }
            });
            phase("30 participating, rapid target switching (9 spawners)", n, () -> defaults(30), t -> {
                for (int p = 0; p < 30; p++) {
                    if (due(t, p)) {
                        send(player(p), fresh.get(random.nextInt(fresh.size())), true);
                    }
                }
            });
            phase("30 participating, unchanged target with known revision", n, () -> {
                defaults(30);
                known.clear();
                send(player(0), fresh.get(4), false);
                Message.Result result = (Message.Result) Codec.decode(reply, Direction.CLIENTBOUND);
                known.add(queryFrame(level.dimension().identifier().toString(), spawners.get(4),
                        result.answers().getFirst().revision()));
            }, t -> {
                for (int p = 0; p < 30; p++) {
                    if (due(t, p)) {
                        send(player(p), known.getFirst(), true);
                    }
                }
            });
            phase("30 participating, targets in unloaded chunks", n, () -> defaults(30), t -> {
                for (int p = 0; p < 30; p++) {
                    if (due(t, p)) {
                        send(player(p), unloaded, true);
                    }
                }
            });
            phase("heavy: 100 participating at 4 req/s", n, () -> defaults(100), t -> {
                for (int p = 0; p < 100; p++) {
                    if (due(t, p)) {
                        send(player(p), fresh.get(random.nextInt(fresh.size())), true);
                    }
                }
            });
            phase("overload: 100 participating, 8 queries each every tick", n, () -> defaults(100), t -> {
                for (int p = 0; p < 100; p++) {
                    for (int i = 0; i < 8; i++) {
                        send(player(p), fresh.get(random.nextInt(fresh.size())), true);
                    }
                }
            });
            phase("recovery: the same 100 flooding players back to 4 req/s", n, () -> { }, t -> {
                for (int p = 0; p < 100; p++) {
                    if (due(t, p)) {
                        send(player(p), fresh.get(random.nextInt(fresh.size())), true);
                    }
                }
            });
            phase("malformed flood: 100 participating, 10 random frames each per tick", n, () -> defaults(100),
                    t -> {
                        for (int p = 0; p < 100; p++) {
                            for (int i = 0; i < 10; i++) {
                                byte[] frame = new byte[1 + random.nextInt(256)];
                                random.nextBytes(frame);
                                frame[0] = 0x55; // unknown type: malformed for a session
                                send(player(p), frame, false);
                            }
                        }
                    });
            phase("repeated handshakes: 100 participating, HELLO every tick", n, () -> defaults(100), t -> {
                for (int p = 0; p < 100; p++) {
                    send(player(p), HELLO, false);
                }
            });
            phase("invalid traffic: 100 non-negotiated players, 10 random frames each per tick", n,
                    () -> defaults(0), t -> {
                        for (int p = 0; p < 100; p++) {
                            for (int i = 0; i < 10; i++) {
                                byte[] frame = new byte[1 + random.nextInt(256)];
                                random.nextBytes(frame);
                                if (frame[0] == 0x01) {
                                    frame[0] = 0x55; // not a HELLO: keep these players non-negotiated
                                }
                                send(player(p), frame, false);
                            }
                        }
                    });
            phase("reconnect storm: 100 players HELLO and disconnect every tick", n, () -> defaults(0), t -> {
                for (int p = 0; p < 100; p++) {
                    send(player(p), HELLO, false);
                    companion.disconnect(player(p).getUUID());
                }
            });
            phase("artificial lag (+70 ms per tick, about 13 TPS), 30 participating", 200, () -> defaults(30), t -> {
                long until = System.nanoTime() + 70_000_000L;
                while (System.nanoTime() < until) {
                    Thread.onSpinWait();
                }
                for (int p = 0; p < 30; p++) {
                    if (due(t, p)) {
                        send(player(p), fresh.get(4), true);
                    }
                }
            });
            phase("10,000 trial spawner block entities, no queries", n, () -> {
                bigWorld();
                defaults(0);
            }, t -> { });
            phase("10,000 block entities, 30 participating at 4 req/s", n, () -> defaults(30), t -> {
                for (int p = 0; p < 30; p++) {
                    if (due(t, p)) {
                        send(player(p), fresh.get(random.nextInt(fresh.size())), true);
                    }
                }
            });
        }

        /** Places 100 x 100 cooling trial spawners in force-loaded chunks next to the test. */
        void bigWorld() {
            BlockPos origin = center.offset(32, 0, 32);
            for (int cx = origin.getX() >> 4; cx <= (origin.getX() + 99) >> 4; cx++) {
                for (int cz = origin.getZ() >> 4; cz <= (origin.getZ() + 99) >> 4; cz++) {
                    level.setChunkForced(cx, cz, true);
                    level.getChunk(cx, cz); // set-up only: the companion itself never loads chunks
                }
            }
            long endsAt = level.getGameTime() + 1_000_000L;
            for (int x = 0; x < 100; x += 50) {
                for (int z = 0; z < 100; z += 50) {
                    BlockPos a = origin.offset(x, 0, z);
                    BlockPos b = a.offset(49, 0, 49);
                    command("fill " + a.getX() + " " + a.getY() + " " + a.getZ() + " " + b.getX() + " " + b.getY()
                            + " " + b.getZ() + " " + coolingSpawnerNbt(endsAt));
                }
            }
            int count = 0;
            for (int cx = origin.getX() >> 4; cx <= (origin.getX() + 99) >> 4; cx++) {
                for (int cz = origin.getZ() >> 4; cz <= (origin.getZ() + 99) >> 4; cz++) {
                    count += level.getChunk(cx, cz).getBlockEntities().size();
                }
            }
            notes.append("- Block entities placed in the 10,000-block-entity world: ").append(count).append('\n');
        }

        // ---- driver ------------------------------------------------------------------------------------------

        void tick() {
            if (done) {
                return;
            }
            if (phase < 0 || phaseTick > phases.get(phase).ticks()) {
                finishPhase();
                phase++;
                if (phase == phases.size()) {
                    heap();
                    report();
                    done = true;
                    pace = false;
                    tickTarget = null;
                    return;
                }
                current = new Stats(phases.get(phase).name());
                tickTarget = null;
                phases.get(phase).begin().run();
                startStats = companion == null ? null : companion.stats();
                startCompanion = companion;
                startGc = gc();
                phaseTick = 1;
                return;
            }
            tickTarget = current;
            tickNanos = 0;
            phases.get(phase).tick().accept(phaseTick);
            current.companionTick.add(tickNanos);
            if (tickNanos > current.worstCompanionTick) {
                current.worstCompanionTick = tickNanos;
                current.worstCompanionAt = now();
            }
            current.ticks++;
            phaseTick++;
        }

        void finishPhase() {
            if (phase >= 0) {
                current.sessionsAtEnd = companion == null ? 0 : companion.sessionCount();
                if (companion != null) {
                    CompanionEndpoint.Stats end = companion.stats();
                    CompanionEndpoint.Stats start = companion == startCompanion && startStats != null ? startStats
                            : new CompanionEndpoint.Stats(0, 0, 0, 0, 0, 0, 0, 0);
                    current.dropped = end.dropped() - start.dropped();
                    current.ignored = end.ignored() - start.ignored();
                    current.malformed = end.malformed() - start.malformed();
                    current.decodedQueries = end.queries() - start.queries();
                }
                long[] gcNow = gc();
                current.gcCount = gcNow[0] - startGc[0];
                current.gcMillis = gcNow[1] - startGc[1];
                phases.get(phase).end().run();
                if (!current.name.startsWith("warm-up")) {
                    results.add(current);
                }
            }
        }

        /** Approximate heap retained per session: used heap after GC with 1,000 sessions open, then closed. */
        void heap() {
            for (int p = 0; p < 1000; p++) {
                player(p);
            }
            companion = new CompanionServer(server, CompanionConfig.defaults(), LOGGER);
            long before = usedAfterGc();
            negotiate(1000);
            long open = usedAfterGc();
            int sessions = companion.sessionCount();
            for (int p = 0; p < 1000; p++) {
                companion.disconnect(player(p).getUUID());
            }
            long closed = usedAfterGc();
            notes.append(String.format(Locale.ROOT, "- Heap with %d sessions open: %+d bytes (%.0f bytes per session);"
                    + " after disconnecting all: %+d bytes, %d sessions left (approximate: used heap after"
                    + " System.gc())%n", sessions, open - before, (open - before) / (double) sessions,
                    closed - before, companion.sessionCount()));
        }

        static long usedAfterGc() {
            for (int i = 0; i < 3; i++) {
                System.gc();
            }
            Runtime rt = Runtime.getRuntime();
            return rt.totalMemory() - rt.freeMemory();
        }

        void report() {
            StringBuilder out = new StringBuilder();
            Runtime rt = Runtime.getRuntime();
            out.append("# Unified Server Fabric SC3 benchmark (simulated load)\n\n");
            out.append(String.format(Locale.ROOT, "- Java %s (%s %s), %d processors, max heap %d MiB, %s %s%n",
                    Runtime.version(), System.getProperty("java.vm.vendor"), System.getProperty("java.vm.name"),
                    rt.availableProcessors(), rt.maxMemory() >> 20, System.getProperty("os.name"),
                    System.getProperty("os.arch")));
            out.append("- The game-test server is paced to 20 ticks per second; waiting is excluded from tick times.\n");
            out.append("- Frames go straight into CompanionServer.receive from fake players on the server thread;"
                    + " no network, no real clients. Default limits unless stated.\n");
            out.append("- Wire bytes are estimated: frame bytes plus ").append(WIRE_OVERHEAD)
                    .append(" bytes of custom-payload framing per packet (no TCP/IP headers).\n");
            out.append(notes).append('\n');
            out.append("| Phase | Ticks | Frames | Query µs mean / p50 / p95 / p99 / max | Companion µs per tick"
                    + " mean / p99 / max | Server tick ms mean / p95 / p99 / max | Alloc B/frame | Replies OK / 304"
                    + " / unavail / unsupp / BUSY / fail / welcome | In / out B/s (wire est.) | Sessions at end |\n");
            out.append("| --- | ---: | ---: | --- | --- | --- | ---: | --- | --- | ---: |\n");
            for (Stats s : results) {
                long[] q = s.query.sorted();
                long[] c = s.companionTick.sorted();
                long[] t = s.serverTick.sorted();
                double seconds = Math.max(1, s.ticks) / 20.0;
                out.append(String.format(Locale.ROOT,
                        "| %s | %d | %d | %s | %.1f / %.1f / %.1f | %.2f / %.2f / %.2f / %.2f | %s | %d / %d / %d / %d"
                                + " / %d / %d / %d | %.0f / %.0f | %d |%n",
                        s.name, s.ticks, s.frames,
                        q.length == 0 ? "-" : String.format(Locale.ROOT, "%.1f / %.1f / %.1f / %.1f / %.1f",
                                s.query.mean() / 1e3, Samples.pct(q, .5) / 1e3, Samples.pct(q, .95) / 1e3,
                                Samples.pct(q, .99) / 1e3, Samples.pct(q, 1) / 1e3),
                        s.companionTick.mean() / 1e3, Samples.pct(c, .99) / 1e3, Samples.pct(c, 1) / 1e3,
                        s.serverTick.mean() / 1e6, Samples.pct(t, .95) / 1e6, Samples.pct(t, .99) / 1e6,
                        Samples.pct(t, 1) / 1e6,
                        s.framesAllocMeasured == 0 ? "-" : String.valueOf(s.allocated / s.framesAllocMeasured),
                        s.ok, s.notModified, s.unavailable, s.unsupported, s.busy, s.failure, s.welcome,
                        (s.bytesIn + s.frames * WIRE_OVERHEAD) / seconds,
                        (s.bytesOut + s.replies * WIRE_OVERHEAD) / seconds, s.sessionsAtEnd));
            }
            out.append("\n| Phase | Decoded queries | Dropped unread | Ignored | Malformed | Alloc B per replied /"
                    + " silent frame | GC count / ms | Worst companion tick at | Worst server tick (ms) at |\n");
            out.append("| --- | ---: | ---: | ---: | ---: | --- | --- | --- | --- |\n");
            for (Stats s : results) {
                out.append(String.format(Locale.ROOT, "| %s | %d | %d | %d | %d | %s / %s | %d / %d | %.1f µs at %s |"
                                + " %.2f at %s |%n", s.name, s.decodedQueries, s.dropped, s.ignored, s.malformed,
                        s.repliedFrames == 0 ? "-" : String.valueOf(s.allocReplied / s.repliedFrames),
                        s.silentFrames == 0 ? "-" : String.valueOf(s.allocSilent / s.silentFrames),
                        s.gcCount, s.gcMillis, s.worstCompanionTick / 1e3, s.worstCompanionAt,
                        s.worstServerTick / 1e6, s.worstServerAt));
            }
            String report = out.toString();
            LOGGER.info("\n{}", report);
            String file = System.getProperty("unified_server.benchmark.report");
            if (file != null) {
                try {
                    Files.createDirectories(Path.of(file).getParent());
                    Files.writeString(Path.of(file), report);
                } catch (java.io.IOException e) {
                    LOGGER.warn("Could not write the benchmark report to {}", file, e);
                }
            }
        }
    }
}
