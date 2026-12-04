package unified.server.paper;

import java.lang.management.ManagementFactory;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.function.IntConsumer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Server;
import org.bukkit.ServerTickManager;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.TrialSpawner;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.messaging.StandardMessenger;
import org.slf4j.helpers.NOPLogger;
import unified.protocol.NamespacedId;
import unified.protocol.ProtocolLimits;
import unified.protocol.Revision;
import unified.protocol.Target;
import unified.protocol.capability.TrialSpawnerCooldown;
import unified.protocol.message.Answer;
import unified.protocol.message.CapabilityQuery;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.Message;
import unified.protocol.message.Status;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.CompanionEndpoint;
import unified.protocol.server.Extracted;

/**
 * SC4.1 offline benchmark of the Paper adapter, runnable without a Minecraft server (and so without the EULA): frames
 * from simulated players enter Paper API's real {@link StandardMessenger} and reach the production
 * {@link PaperCompanion}, {@link PaperTargetChecks} and {@link TrialSpawnerReader} with the default limits. The world
 * is a set of JDK proxies (chunk loaded, block type, trial spawner state), so world access costs here are NOT Paper's
 * (the in-server benchmark, {@code :tests:server-runtime:runPaperBenchmark}, measures those); ticks are synthetic
 * (a clock advanced 50 ms per tick, no sleeping), so tick and TPS figures do not exist here. Output:
 * {@code build/adapter-benchmark/adapter-benchmark.md} and {@code .json}.
 */
@SuppressWarnings("deprecation") // dispatchIncomingMessage(Player, ...): the path Paper takes for play-phase payloads
public final class AdapterBenchmark {
    private static final int X = 0, Y = 100, Z = 2, REPETITIONS = 5;
    private static final NamespacedId SPAWNER_ID = NamespacedId.parse("minecraft:trial_spawner");
    private static final NamespacedId OVERWORLD = NamespacedId.parse("minecraft:overworld");
    private static final byte[] HELLO = Codec.encode(new Message.Hello(1, 1), Direction.SERVERBOUND);
    private static final com.sun.management.ThreadMXBean THREADS =
            (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();

    private record Phase(String name, int ticks, Runnable setup, IntConsumer load) {
    }

    private static final class Stats {
        final List<Long> query = new ArrayList<>();
        final List<Long> perTick = new ArrayList<>();
        final List<Double> repetitionMeans = new ArrayList<>();
        long frames, alloc, bytesIn, bytesOut, ok, notModified, unavailable, unsupported, busy, failure, welcome;
        long decoded, dropped, ignored, ticks, tickNanos;
        final List<Integer> firstOk = new ArrayList<>();
    }

    private final SplittableRandom random = new SplittableRandom(7);
    private final Map<String, Stats> results = new java.util.LinkedHashMap<>();
    private final List<String> stageLines = new ArrayList<>();
    private final List<SimulatedPlayer> players = new ArrayList<>();
    private final List<SimulatedPlayer> strangers = new ArrayList<>();
    private final List<byte[]> outbox = new ArrayList<>();
    private final StandardMessenger messenger = new StandardMessenger();
    private long nanos;
    private int tick;
    private int requestId = 1;
    private final Server server;
    private final World world;
    private final Plugin plugin;
    private PaperCompanion companion;
    private Stats current;

    private AdapterBenchmark() {
        Map<Long, Block> blocks = new HashMap<>();
        ServerTickManager ticks = proxy(ServerTickManager.class, Map.of());
        PluginManager plugins = proxy(PluginManager.class, Map.of());
        Server[] s = new Server[1];
        World[] w = new World[1];
        Map<String, Answer1> worldAnswers = new HashMap<>();
        worldAnswers.put("getKey", a -> NamespacedKey.minecraft("overworld"));
        worldAnswers.put("getMinHeight", a -> -64);
        worldAnswers.put("getMaxHeight", a -> 320);
        worldAnswers.put("isChunkLoaded", a -> Math.abs((int) a[0]) < 100 && Math.abs((int) a[1]) < 100);
        worldAnswers.put("getGameTime", a -> 1_000L + tick);
        worldAnswers.put("getBlockAt", a -> blocks.computeIfAbsent(key((int) a[0], (int) a[1], (int) a[2]),
                k -> block(w, (int) a[0], (int) a[2])));
        w[0] = proxy(World.class, worldAnswers);
        s[0] = proxy(Server.class, Map.of("isPrimaryThread", a -> true, "getCurrentTick", a -> tick,
                "getMessenger", a -> messenger, "getPluginManager", a -> plugins, "getServerTickManager",
                a -> ticks));
        server = s[0];
        world = w[0];
        plugin = proxy(Plugin.class, Map.of("getServer", a -> server, "isEnabled", a -> true, "getName",
                a -> "UnifiedServer"));
    }

    private static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFF) << 38 | ((long) z & 0x3FFFFFF) << 12 | (y & 0xFFF);
    }

    /** x = 0: cooling down (normal), x = 2: cooling down (ominous: same state data), x = -2: waiting for players. */
    private Block block(World[] w, int x, int z) {
        boolean cooling = x != -2;
        org.bukkit.block.data.type.TrialSpawner.State state = cooling
                ? org.bukkit.block.data.type.TrialSpawner.State.COOLDOWN
                : org.bukkit.block.data.type.TrialSpawner.State.WAITING_FOR_PLAYERS;
        org.bukkit.block.data.type.TrialSpawner data = proxy(org.bukkit.block.data.type.TrialSpawner.class,
                Map.of("getTrialSpawnerState", a -> state, "isOminous", a -> x == 2));
        TrialSpawner spawner = proxy(TrialSpawner.class, Map.of("getCooldownEnd", a -> 1_000_000L));
        return proxy(Block.class, Map.of("getType", a -> Material.TRIAL_SPAWNER, "getBlockData", a -> data,
                "getState", a -> spawner, "getWorld", a -> w[0], "getX", a -> x, "getY", a -> Y, "getZ", a -> z));
    }

    @FunctionalInterface
    private interface Answer1 {
        Object apply(Object[] args);
    }

    private static <T> T proxy(Class<T> type, Map<String, Answer1> answers) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (p, m, args) -> {
            Answer1 answer = answers.get(m.getName());
            if (answer != null) {
                return answer.apply(args);
            }
            return switch (m.getName()) {
                case "hashCode" -> System.identityHashCode(p);
                case "equals" -> p == args[0];
                case "toString" -> type.getSimpleName();
                default -> zero(m.getReturnType());
            };
        }));
    }

    private static Object zero(Class<?> r) {
        if (r == boolean.class) {
            return false;
        }
        if (r == int.class) {
            return 0;
        }
        if (r == long.class) {
            return 0L;
        }
        if (r == double.class) {
            return 0.0;
        }
        return null;
    }

    // ---- load ----

    private void freshCompanion() {
        if (companion != null) {
            messenger.unregisterIncomingPluginChannel(plugin);
            messenger.unregisterOutgoingPluginChannel(plugin);
        }
        companion = new PaperCompanion(plugin, CompanionConfig.defaults(), NOPLogger.NOP_LOGGER, () -> nanos);
        companion.register();
    }

    private byte[] query(Target.Block target, Revision known) {
        return Codec.encode(new Message.Query(requestId++, OVERWORLD, target, List.of(new CapabilityQuery(0, known))),
                Direction.SERVERBOUND);
    }

    private static Target.Block at(int x, int y, int z) {
        return new Target.Block(x, y, z, SPAWNER_ID);
    }

    private void negotiate(int count) {
        for (int i = 0; i < count; i++) {
            send(players.get(i), HELLO, false);
        }
    }

    private void send(SimulatedPlayer p, byte[] frame, boolean timed) {
        long allocated = THREADS.getCurrentThreadAllocatedBytes();
        long started = System.nanoTime();
        messenger.dispatchIncomingMessage(p.player, ProtocolLimits.CHANNEL, frame);
        long spent = System.nanoTime() - started;
        long bytes = THREADS.getCurrentThreadAllocatedBytes() - allocated;
        if (current != null) {
            current.alloc += bytes;
            current.tickNanos += spent;
            current.frames++;
            current.bytesIn += frame.length + 21;
            if (timed) {
                current.query.add(spent);
            }
        }
    }

    private IntConsumer steady(int participants, java.util.function.IntFunction<byte[]> frame) {
        return t -> {
            for (int i = 0; i < participants; i++) {
                if ((t + i) % 5 == 0) {
                    send(players.get(i), frame.apply(i), true);
                }
            }
        };
    }

    private void randomFrames(List<SimulatedPlayer> from) {
        for (SimulatedPlayer p : from) {
            for (int k = 0; k < 10; k++) {
                byte[] frame = new byte[1 + random.nextInt(300)];
                random.nextBytes(frame);
                send(p, frame, false);
            }
        }
    }

    private List<Phase> phases() {
        Target.Block normal = at(X, Y, Z);
        Target.Block ominous = at(X + 2, Y, Z);
        Target.Block idle = at(X - 2, Y, Z);
        Target.Block unloaded = at(1_000_000, 64, 1_000_000);
        Revision known = TrialSpawnerCooldown.revision(true, 1_000_000L, false);
        List<Phase> list = new ArrayList<>();
        list.add(new Phase("channel not registered (no Unified listener; Messenger only)", 300, () -> {
            messenger.unregisterIncomingPluginChannel(plugin);
            messenger.unregisterOutgoingPluginChannel(plugin);
        }, steady(30, i -> query(normal, Revision.NONE))));
        list.add(new Phase("plugin enabled, zero participants", 300, this::freshCompanion, t -> { }));
        list.add(new Phase("1 participating, 4 req/s", 300, () -> negotiate(1),
                steady(1, i -> query(normal, Revision.NONE))));
        list.add(new Phase("10 participating, 4 req/s", 300, () -> negotiate(10),
                steady(10, i -> query(normal, Revision.NONE))));
        list.add(new Phase("30 participating, 4 req/s", 300, () -> negotiate(30),
                steady(30, i -> query(normal, Revision.NONE))));
        list.add(new Phase("100 sessions, 10 participating", 300, () -> negotiate(100),
                steady(10, i -> query(normal, Revision.NONE))));
        list.add(new Phase("30 participating, switching normal / ominous / idle", 300, () -> negotiate(30),
                steady(30, i -> query(switch (random.nextInt(3)) {
                    case 0 -> normal;
                    case 1 -> ominous;
                    default -> idle;
                }, Revision.NONE))));
        list.add(new Phase("30 participating, known revision", 300, () -> negotiate(30),
                steady(30, i -> query(normal, known))));
        list.add(new Phase("30 participating, unloaded chunks", 300, () -> negotiate(30),
                steady(30, i -> query(unloaded, Revision.NONE))));
        list.add(new Phase("heavy: 100 participating, 4 req/s", 300, () -> negotiate(100),
                steady(100, i -> query(normal, Revision.NONE))));
        list.add(new Phase("overload: 100 × 8 queries every tick", 300, () -> negotiate(100), t -> {
            for (SimulatedPlayer p : players) {
                for (int k = 0; k < 8; k++) {
                    send(p, query(normal, Revision.NONE), true);
                }
            }
        }));
        list.add(new Phase("recovery: the same 100 back to 4 req/s", 300, () -> { },
                steady(100, i -> query(normal, Revision.NONE))));
        list.add(new Phase("malformed: 100 negotiated × 10 random frames per tick", 300, () -> negotiate(100),
                t -> randomFrames(players)));
        list.add(new Phase("repeated HELLO: 100 negotiated, every tick", 300, () -> negotiate(100),
                t -> players.forEach(p -> send(p, HELLO, false))));
        list.add(new Phase("invalid: 100 non-negotiated × 10 random frames per tick", 300, () -> { },
                t -> randomFrames(strangers)));
        list.add(new Phase("reconnect storm: 100 HELLO + disconnect per tick", 300, () -> { },
                t -> players.forEach(p -> {
                    send(p, HELLO, false);
                    companion.endpoint().disconnect(p.id);
                })));
        return list;
    }

    // ---- run ----

    private void run(boolean measured) {
        freshCompanion();
        for (Phase phase : phases()) {
            current = null;
            phase.setup().run();
            outbox.clear(); // setup HELLO replies are not the phase's traffic
            Stats stats = results.computeIfAbsent(phase.name(), n -> new Stats());
            current = measured ? stats : new Stats();
            CompanionEndpoint.Stats start = companion.endpoint().stats();
            long phaseNanos = 0;
            long okBefore = current.ok;
            int firstOk = -1;
            for (int t = 0; t < phase.ticks(); t++) {
                tick++;
                nanos += 50_000_000L;
                current.tickNanos = 0;
                phase.load().accept(t);
                long spent = current.tickNanos; // dispatch time only, not the harness building frames
                current.perTick.add(spent);
                current.ticks++;
                phaseNanos += spent;
                drain();
                if (firstOk < 0 && current.ok > okBefore) {
                    firstOk = t;
                }
            }
            if (firstOk >= 0) {
                current.firstOk.add(firstOk);
            }
            CompanionEndpoint.Stats end = companion.endpoint().stats();
            current.decoded += end.queries() - start.queries();
            current.dropped += end.dropped() - start.dropped();
            current.ignored += end.ignored() - start.ignored();
            current.repetitionMeans.add(phaseNanos / 1e3 / phase.ticks());
            if (!phase.name().startsWith("overload")) {
                // Overload keeps its sessions: recovery measures the same, previously flooding sessions.
                players.forEach(p -> companion.endpoint().disconnect(p.id));
            }
        }
        current = null;
    }

    private void drain() {
        for (byte[] frame : outbox) {
            current.bytesOut += frame.length + 21;
            switch (Codec.decode(frame, Direction.CLIENTBOUND)) {
                case Message.Result r -> {
                    for (Answer a : r.answers()) {
                        switch (a.status()) {
                            case OK -> current.ok++;
                            case NOT_MODIFIED -> current.notModified++;
                            case UNAVAILABLE -> current.unavailable++;
                            case UNSUPPORTED -> current.unsupported++;
                            default -> { }
                        }
                    }
                }
                case Message.Busy b -> current.busy++;
                case Message.Failure f -> current.failure++;
                case Message.Welcome w -> current.welcome++;
                default -> { }
            }
        }
        outbox.clear();
    }

    private void stages() {
        freshCompanion();
        SimulatedPlayer p = players.getFirst();
        SimulatedPlayer stranger = strangers.getFirst();
        byte[] frame = query(at(X, Y, Z), Revision.NONE);
        Message.Query decoded = (Message.Query) Codec.decode(frame, Direction.SERVERBOUND);
        Block block = world.getBlockAt(X, Y, Z);
        CompanionConfig config = CompanionConfig.defaults();
        Extracted extracted = TrialSpawnerReader.read(block, server.getServerTickManager());
        Message.Result result = new Message.Result(1, List.of(new Answer(0, Status.OK, extracted.revision(),
                extracted.data())));
        messenger.registerIncomingPluginChannel(plugin, "unified:bench_noop", (c, pl, m) -> { });
        stage("1. Plugin message reception (StandardMessenger dispatch to a no-op listener)",
                () -> messenger.dispatchIncomingMessage(p.player, "unified:bench_noop", frame));
        stage("2. Early admission, no session (endpoint receive; dropped on the first byte)",
                () -> companion.endpoint().receive(stranger.player, frame, tick));
        stage("3. Protocol decoding of a query (Codec.decode)", () -> Codec.decode(frame, Direction.SERVERBOUND));
        stage("4. Security validation (PaperTargetChecks, fake world)", () -> {
            PaperTargetChecks checks = new PaperTargetChecks(p.player, config);
            if (!(checks.inPlayerDimension(decoded.dimension()) && checks.isLoaded(decoded.target())
                    && checks.withinReach(decoded.target())
                    && checks.typeMatches(decoded.target(), TrialSpawnerCooldown.GRANT)
                    && checks.permitted(TrialSpawnerCooldown.GRANT))) {
                throw new IllegalStateException("validation failed in the stage benchmark");
            }
        });
        stage("5. Trial Spawner state lookup (TrialSpawnerReader.read, fake block)",
                () -> TrialSpawnerReader.read(block, server.getServerTickManager()));
        stage("6. Response encoding (Codec.encode of one RESULT)", () -> Codec.encode(result, Direction.CLIENTBOUND));
        stageLines.add("| 7. Packet sending (Player.sendPluginMessage) | Not measured (no connection offline) | - |");
        outbox.clear();
    }

    private void stage(String name, Runnable op) {
        for (int i = 0; i < 200_000; i++) {
            op.run();
        }
        long[] runs = new long[REPETITIONS];
        long bytes = 0;
        for (int r = 0; r < REPETITIONS; r++) {
            long allocated = THREADS.getCurrentThreadAllocatedBytes();
            long started = System.nanoTime();
            for (int i = 0; i < 200_000; i++) {
                op.run();
            }
            runs[r] = System.nanoTime() - started;
            bytes += THREADS.getCurrentThreadAllocatedBytes() - allocated;
        }
        Arrays.sort(runs);
        stageLines.add(String.format(Locale.ROOT, "| %s | %.0f (%.0f-%.0f) | %.0f |", name,
                runs[REPETITIONS / 2] / 200_000.0, runs[0] / 200_000.0, runs[REPETITIONS - 1] / 200_000.0,
                bytes / (double) REPETITIONS / 200_000.0));
    }

    private String memory() {
        freshCompanion();
        List<SimulatedPlayer> many = new ArrayList<>();
        for (int i = 0; i < 10_000; i++) {
            many.add(new SimulatedPlayer("memory-" + i, server, world, 0.5, Y, 0.5, outbox::add));
        }
        usedAfterGc();
        long before = usedAfterGc();
        many.forEach(p -> companion.endpoint().receive(p.player, HELLO, tick));
        int sessions = companion.endpoint().sessionCount();
        outbox.clear();
        long open = usedAfterGc();
        many.forEach(p -> companion.endpoint().disconnect(p.id));
        long after = usedAfterGc();
        return String.format(Locale.ROOT, "%d sessions: %+d bytes (%d per session); after disconnecting all: %+d"
                + " bytes, %d sessions left", sessions, open - before, (open - before) / Math.max(1, sessions),
                after - before, companion.endpoint().sessionCount());
    }

    private static long usedAfterGc() {
        for (int i = 0; i < 3; i++) {
            System.gc();
        }
        Runtime r = Runtime.getRuntime();
        return r.totalMemory() - r.freeMemory();
    }

    // ---- report ----

    private static String percentiles(List<Long> values) {
        if (values.isEmpty()) {
            return "-";
        }
        long[] v = values.stream().mapToLong(Long::longValue).sorted().toArray();
        return String.format(Locale.ROOT, "%.2f / %.2f / %.2f / %.2f / %.1f", Arrays.stream(v).average().orElse(0) / 1e3,
                v[(int) (v.length * 0.50)] / 1e3, v[Math.min(v.length - 1, (int) (v.length * 0.95))] / 1e3,
                v[Math.min(v.length - 1, (int) (v.length * 0.99))] / 1e3, v[v.length - 1] / 1e3);
    }

    private static String perTick(Stats s) {
        long[] v = s.perTick.stream().mapToLong(Long::longValue).sorted().toArray();
        double[] reps = s.repetitionMeans.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        return String.format(Locale.ROOT, "%.1f / %.1f / %.1f (rep. means %.1f-%.1f)",
                Arrays.stream(v).average().orElse(0) / 1e3, v[Math.min(v.length - 1, (int) (v.length * 0.99))] / 1e3,
                v[v.length - 1] / 1e3, reps[0], reps[reps.length - 1]);
    }

    public static void main(String[] args) throws Exception {
        AdapterBenchmark b = new AdapterBenchmark();
        for (int i = 0; i < 100; i++) {
            b.players.add(new SimulatedPlayer("bench-" + i, b.server, b.world, X + 0.5, Y, 0.5, b.outbox::add));
            b.strangers.add(new SimulatedPlayer("stranger-" + i, b.server, b.world, X + 0.5, Y, 0.5, b.outbox::add));
        }
        long warmStart = System.nanoTime();
        for (int i = 0; i < 3; i++) {
            b.run(false); // warm-up, discarded
        }
        double warmSeconds = (System.nanoTime() - warmStart) / 1e9;
        b.results.clear();
        for (int i = 0; i < REPETITIONS; i++) {
            b.run(true);
        }
        b.stages();
        String memory = b.memory();
        Runtime rt = Runtime.getRuntime();
        String env = String.format(Locale.ROOT, "Java %s (%s), %d processors, max heap %d MiB, %s %s %s",
                System.getProperty("java.runtime.version"), System.getProperty("java.vm.name"),
                rt.availableProcessors(), rt.maxMemory() >> 20, System.getProperty("os.name"),
                System.getProperty("os.version"), System.getProperty("os.arch"));
        StringBuilder md = new StringBuilder("# Unified Server Paper SC4.1 offline adapter benchmark\n\n");
        md.append("- ").append(env).append('\n');
        md.append("- Paper API ").append(System.getProperty("unified.bench.paperApi", "?")).append("; no server,"
                + " fake world (JDK proxies); synthetic ticks (clock +50 ms per tick, no sleeping).\n");
        md.append(String.format(Locale.ROOT, "- Warm-up: 3 full passes (%.1f s, discarded); measured: %d passes,"
                + " pooled.\n", warmSeconds, REPETITIONS));
        md.append("- Wire bytes estimated: frame + 21 bytes of custom-payload framing.\n");
        md.append("- Session memory (used heap after System.gc(), approximate): ").append(memory).append("\n\n");
        md.append("| Phase | Ticks | Frames | Query µs mean / p50 / p95 / p99 / max | Adapter µs per tick mean / p99 /"
                + " max | Alloc B/frame | OK / 304 / unavail / unsupp / BUSY / fail / welcome | Decoded / dropped /"
                + " ignored | In / out B per tick | First OK at tick (per pass) |\n"
                + "| --- | ---: | ---: | --- | --- | ---: | --- | --- | --- | --- |\n");
        StringBuilder json = new StringBuilder("{\n  \"environment\": \"").append(env).append("\",\n  \"phases\": [\n");
        int i = 0;
        for (Map.Entry<String, Stats> e : b.results.entrySet()) {
            Stats s = e.getValue();
            md.append(String.format(Locale.ROOT, "| %s | %d | %d | %s | %s | %s | %d / %d / %d / %d / %d / %d / %d |"
                    + " %d / %d / %d | %.0f / %.0f | %s |\n", e.getKey(), s.ticks, s.frames, percentiles(s.query),
                    perTick(s), s.frames == 0 ? "-" : String.valueOf(s.alloc / s.frames), s.ok, s.notModified,
                    s.unavailable, s.unsupported, s.busy, s.failure, s.welcome, s.decoded, s.dropped, s.ignored,
                    s.bytesIn / (double) s.ticks, s.bytesOut / (double) s.ticks, s.firstOk.isEmpty() ? "-"
                    : s.firstOk.stream().sorted().toList().toString()));
            json.append(String.format(Locale.ROOT, "    {\"phase\": \"%s\", \"ticks\": %d, \"frames\": %d,"
                    + " \"queryMicros\": \"%s\", \"adapterMicrosPerTick\": \"%s\", \"allocBytesPerFrame\": %d,"
                    + " \"ok\": %d, \"notModified\": %d, \"unavailable\": %d, \"busy\": %d, \"welcome\": %d,"
                    + " \"decoded\": %d, \"dropped\": %d, \"ignored\": %d}%s\n", e.getKey(), s.ticks, s.frames,
                    percentiles(s.query), perTick(s), s.frames == 0 ? 0 : s.alloc / s.frames, s.ok, s.notModified,
                    s.unavailable, s.busy, s.welcome, s.decoded, s.dropped, s.ignored,
                    ++i < b.results.size() ? "," : ""));
        }
        md.append("\n## Stages (warmed, 200,000 operations × ").append(REPETITIONS)
                .append(")\n\n| Stage | ns per operation, median (min-max) | Bytes allocated per operation |\n"
                        + "| --- | ---: | ---: |\n");
        b.stageLines.forEach(l -> md.append(l).append('\n'));
        json.append("  ],\n  \"memory\": \"").append(memory).append("\"\n}\n");
        Path out = Path.of(args[0]);
        Files.createDirectories(out);
        Files.writeString(out.resolve("adapter-benchmark.md"), md, StandardCharsets.UTF_8);
        Files.writeString(out.resolve("adapter-benchmark.json"), json, StandardCharsets.UTF_8);
        System.out.println(md);
    }
}
