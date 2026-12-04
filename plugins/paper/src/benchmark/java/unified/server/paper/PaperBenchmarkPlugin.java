package unified.server.paper;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.SplittableRandom;
import java.util.function.IntConsumer;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.TrialSpawner;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.Messenger;
import unified.protocol.MonotonicClock;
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
 * SC4.1 benchmark of Unified Server Paper inside a real Paper server (development only, never distributed). Frames
 * from simulated players ({@link SimulatedPlayer}) enter through Paper's own {@link Messenger#dispatchIncomingMessage}
 * into the production {@link PaperCompanion}, which reads real trial spawners in a real, isolated world. Not measured
 * here: network I/O, Minecraft's packet decoding and task scheduling before dispatch, and the real send (the simulated
 * player counts frames instead). Results go to {@code -Dunified.bench.report} (Markdown) and the same path with
 * {@code .json}; then the server stops.
 *
 * <p>{@code dispatchIncomingMessage(Player, ...)} is deprecated in favour of the connection overload, but it is still
 * the exact path Paper takes for a play-phase custom payload, so the benchmark uses it on purpose.
 */
@SuppressWarnings("deprecation")
public final class PaperBenchmarkPlugin extends JavaPlugin implements Listener {
    private static final String CHANNEL = ProtocolLimits.CHANNEL;
    private static final String NOOP_CHANNEL = "unified:bench_noop";
    private static final int X = 0, Y = 100, Z = 2;
    private static final NamespacedId SPAWNER_ID = NamespacedId.parse("minecraft:trial_spawner");
    private static final com.sun.management.ThreadMXBean THREADS =
            (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();

    /** One measured phase: per-tick load, optional setup and teardown. */
    private record Phase(String name, int ticks, Runnable setup, IntConsumer load) {
    }

    /** What one phase measured. */
    private static final class Stats {
        final String name;
        final List<Long> query = new ArrayList<>();
        final List<Long> companion = new ArrayList<>();
        final List<Double> server = new ArrayList<>();
        long frames, bytesIn, alloc, replied, silent, ok, notModified, unavailable, unsupported, busy, failure, welcome;
        long bytesOut, gcCount, gcMillis, tickNanos;
        double tps;
        CompanionEndpoint.Stats start, end;

        Stats(String name) {
            this.name = name;
        }
    }

    private final SplittableRandom random = new SplittableRandom(7);
    private final List<Stats> results = new ArrayList<>();
    private final List<String> stageLines = new ArrayList<>();
    private final List<SimulatedPlayer> players = new ArrayList<>();
    private final List<SimulatedPlayer> strangers = new ArrayList<>();
    private final byte[][] ring = new byte[1 << 16][];
    private int ringSize;
    private PaperCompanion companion;
    private Messenger messenger;
    private World world;
    private List<Phase> phases;
    private int phase = -1;
    private int phaseTick;
    private Stats current;
    private long cooldownEnd;
    private int requestId = 1;
    private String memoryLine = "";
    private int lagMillis;

    @Override
    public void onEnable() {
        messenger = getServer().getMessenger();
        world = getServer().getWorlds().getFirst();
        for (int cx = -1; cx <= 0; cx++) {
            for (int cz = -1; cz <= 0; cz++) {
                world.addPluginChunkTicket(cx, cz, this); // the spawners' chunks stay loaded
            }
        }
        companion = new PaperCompanion(this, CompanionConfig.defaults(), getSLF4JLogger(), MonotonicClock.system());
        companion.register();
        getServer().getPluginManager().registerEvents(this, this);
        messenger.registerIncomingPluginChannel(this, NOOP_CHANNEL, (c, p, m) -> { });
        getServer().getScheduler().runTaskLater(this, this::start, 100);
    }

    private void start() {
        placeSpawners();
        for (int i = 0; i < 100; i++) {
            players.add(new SimulatedPlayer("bench-" + i, getServer(), world, X + 0.5, Y, 0.5, this::sent));
            strangers.add(new SimulatedPlayer("stranger-" + i, getServer(), world, X + 0.5, Y, 0.5, this::sent));
        }
        phases = phases();
        getServer().getScheduler().runTaskTimer(this, this::tick, 1, 1);
    }

    private void placeSpawners() {
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 8; z++) {
                world.getBlockAt(x, Y - 1, z).setType(Material.STONE);
                for (int y = Y; y <= Y + 3; y++) {
                    world.getBlockAt(x, y, z).setType(Material.AIR);
                }
            }
        }
        cooldownEnd = world.getGameTime() + 1_000_000;
        spawner(X, Y, Z, true, false);
        spawner(X + 2, Y, Z, true, true);
        spawner(X - 2, Y, Z, false, false);
    }

    private void spawner(int x, int y, int z, boolean cooling, boolean ominous) {
        Block block = world.getBlockAt(x, y, z);
        block.setType(Material.TRIAL_SPAWNER);
        org.bukkit.block.data.type.TrialSpawner data = (org.bukkit.block.data.type.TrialSpawner) block.getBlockData();
        data.setOminous(ominous);
        data.setTrialSpawnerState(cooling ? org.bukkit.block.data.type.TrialSpawner.State.COOLDOWN
                : org.bukkit.block.data.type.TrialSpawner.State.WAITING_FOR_PLAYERS);
        block.setBlockData(data);
        if (cooling) {
            TrialSpawner state = (TrialSpawner) block.getState();
            state.setCooldownEnd(cooldownEnd);
            state.update(true, false);
        }
    }

    // ---- load ----

    private byte[] query(Target.Block target, Revision known) {
        return Codec.encode(new Message.Query(requestId++, NamespacedId.parse(world.getKey().toString()), target,
                List.of(new CapabilityQuery(0, known))), Direction.SERVERBOUND);
    }

    private static Target.Block at(int x, int y, int z) {
        return new Target.Block(x, y, z, SPAWNER_ID);
    }

    private static final byte[] HELLO = Codec.encode(new Message.Hello(1, 1), Direction.SERVERBOUND);

    private void negotiate(int count) {
        for (int i = 0; i < count; i++) {
            send(players.get(i), HELLO, false);
        }
    }

    /** Sends through Paper's dispatch; times it when {@code timed}. */
    private void send(SimulatedPlayer p, byte[] frame, boolean timed) {
        long allocated = THREADS.getCurrentThreadAllocatedBytes();
        long started = System.nanoTime();
        messenger.dispatchIncomingMessage(p.player, CHANNEL, frame);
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

    /** Every participant sends one query every 5 ticks (4 per second), staggered. */
    private IntConsumer steady(int participants, java.util.function.IntFunction<byte[]> frame) {
        return tick -> {
            for (int i = 0; i < participants; i++) {
                if ((tick + i) % 5 == 0) {
                    send(players.get(i), frame.apply(i), true);
                }
            }
        };
    }

    private List<Phase> phases() {
        Target.Block normal = at(X, Y, Z);
        Target.Block ominous = at(X + 2, Y, Z);
        Target.Block idle = at(X - 2, Y, Z);
        Target.Block unloaded = at(1_000_000, 64, 1_000_000);
        Revision known = TrialSpawnerCooldown.revision(true, cooldownEnd, false);
        List<Phase> list = new ArrayList<>();
        list.add(new Phase("warm-up (not a result): 30 participating at 4 req/s", 1200,
                () -> negotiate(30), steady(30, i -> query(normal, Revision.NONE))));
        list.add(new Phase("baseline: companion channel not registered (Paper without Unified Server Paper)", 300,
                this::unregister, tick -> { }));
        list.add(new Phase("plugin enabled, zero participants", 300, this::reregister, tick -> { }));
        list.add(new Phase("1 participating, 4 req/s, one target", 300,
                () -> negotiate(1), steady(1, i -> query(normal, Revision.NONE))));
        list.add(new Phase("10 participating, 4 req/s, one target", 300,
                () -> negotiate(10), steady(10, i -> query(normal, Revision.NONE))));
        list.add(new Phase("30 participating, 4 req/s, one target", 300,
                () -> negotiate(30), steady(30, i -> query(normal, Revision.NONE))));
        list.add(new Phase("100 sessions, 10 participating at 4 req/s", 300,
                () -> negotiate(100), steady(10, i -> query(normal, Revision.NONE))));
        list.add(new Phase("30 participating, switching between normal, ominous and idle spawners", 300,
                () -> negotiate(30), steady(30, i -> query(switch (random.nextInt(3)) {
                    case 0 -> normal;
                    case 1 -> ominous;
                    default -> idle;
                }, Revision.NONE))));
        list.add(new Phase("30 participating, unchanged target with known revision", 300,
                () -> negotiate(30), steady(30, i -> query(normal, known))));
        list.add(new Phase("30 participating, targets in unloaded chunks", 300,
                () -> negotiate(30), steady(30, i -> query(unloaded, Revision.NONE))));
        list.add(new Phase("heavy: 100 participating at 4 req/s", 300,
                () -> negotiate(100), steady(100, i -> query(normal, Revision.NONE))));
        list.add(new Phase("overload: 100 participating, 8 queries each every tick", 300, () -> negotiate(100),
                tick -> {
                    for (SimulatedPlayer p : players) {
                        for (int k = 0; k < 8; k++) {
                            send(p, query(normal, Revision.NONE), true);
                        }
                    }
                }));
        list.add(new Phase("recovery: the same 100 players back to 4 req/s", 300,
                () -> { }, steady(100, i -> query(normal, Revision.NONE))));
        list.add(new Phase("malformed flood: 100 negotiated, 10 random frames each per tick", 300,
                () -> negotiate(100), tick -> randomFrames(players)));
        list.add(new Phase("repeated handshakes: 100 negotiated, HELLO every tick", 300, () -> negotiate(100),
                tick -> players.forEach(p -> send(p, HELLO, false))));
        list.add(new Phase("invalid traffic: 100 non-negotiated, 10 random frames each per tick", 300,
                () -> { }, tick -> randomFrames(strangers)));
        list.add(new Phase("reconnect storm: 100 players HELLO and disconnect every tick", 300, () -> { },
                tick -> players.forEach(p -> {
                    send(p, HELLO, false);
                    companion.endpoint().disconnect(p.id);
                })));
        list.add(new Phase("artificial lag (+70 ms per tick), 30 participating", 200,
                () -> {
                    negotiate(30);
                    lagMillis = 70;
                }, steady(30, i -> query(normal, Revision.NONE))));
        list.add(new Phase("10,000 trial spawner block entities, no queries", 300,
                () -> {
                    lagMillis = 0;
                    placeMany();
                }, tick -> { }));
        list.add(new Phase("10,000 block entities, 30 participating at 4 req/s", 300,
                () -> negotiate(30), steady(30, i -> query(normal, Revision.NONE))));
        return list;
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

    private void unregister() {
        messenger.unregisterIncomingPluginChannel(this, CHANNEL);
    }

    private void reregister() {
        messenger.registerIncomingPluginChannel(this, CHANNEL, companion);
        messenger.registerOutgoingPluginChannel(this, CHANNEL);
    }

    /** 10,000 trial spawners (idle) in a 100 × 100 grid at y = 60, chunks kept loaded by plugin tickets. */
    private void placeMany() {
        for (int cx = 0; cx < 7; cx++) {
            for (int cz = 0; cz < 7; cz++) {
                world.addPluginChunkTicket(10 + cx, 10 + cz, this);
            }
        }
        for (int x = 0; x < 100; x++) {
            for (int z = 0; z < 100; z++) {
                world.getBlockAt(160 + x, 60, 160 + z).setType(Material.TRIAL_SPAWNER);
            }
        }
    }

    // ---- measurement ----

    @EventHandler
    public void onTickEnd(ServerTickEndEvent event) {
        if (current != null) {
            current.server.add(event.getTickDuration());
        }
    }

    private void tick() {
        if (phases == null || phase > phases.size()) {
            return; // finished: the server is stopping
        }
        if (phase == -1 || phaseTick >= phases.get(phase).ticks()) {
            if (phase >= 0) {
                finish();
            }
            phase++;
            if (phase == phases.size()) {
                stages();
                memory();
                report();
                getServer().shutdown();
                phase = phases.size() + 1;
                return;
            }
            phases.get(phase).setup().run();
            phaseTick = 0;
            current = new Stats(phases.get(phase).name());
            current.start = companion.endpoint().stats();
            current.gcCount = -gcCount();
            current.gcMillis = -gcMillis();
            players.forEach(p -> p.framesSent = p.bytesSent = 0);
        }
        current.tickNanos = 0;
        phases.get(phase).load().accept(phaseTick);
        current.companion.add(current.tickNanos); // dispatch time only, not the harness building frames
        if (lagMillis > 0) {
            long until = System.nanoTime() + lagMillis * 1_000_000L;
            while (System.nanoTime() < until) {
                Thread.onSpinWait();
            }
        }
        drain();
        phaseTick++;
    }

    /** Classifies the frames the companion sent this tick (outside the timed region). */
    private void drain() {
        for (SimulatedPlayer p : players) {
            current.bytesOut += p.bytesSent + 21 * p.framesSent;
            p.bytesSent = p.framesSent = 0;
        }
        for (int i = 0; i < ringSize; i++) {
            byte[] frame = ring[i];
            ring[i] = null;
            switch (Codec.decode(frame, Direction.CLIENTBOUND)) {
                case Message.Result r -> {
                    for (Answer a : r.answers()) {
                        if (a.status() == Status.OK) {
                            current.ok++;
                        } else if (a.status() == Status.NOT_MODIFIED) {
                            current.notModified++;
                        } else if (a.status() == Status.UNAVAILABLE) {
                            current.unavailable++;
                        } else if (a.status() == Status.UNSUPPORTED) {
                            current.unsupported++;
                        }
                    }
                }
                case Message.Busy b -> current.busy++;
                case Message.Failure f -> current.failure++;
                case Message.Welcome w -> current.welcome++;
                default -> {
                }
            }
        }
        ringSize = 0;
    }

    /** Called by {@link SimulatedPlayer} through the companion's send. */
    void sent(byte[] frame) {
        if (ringSize < ring.length) {
            ring[ringSize++] = frame;
        }
    }

    private void finish() {
        current.end = companion.endpoint().stats();
        current.gcCount += gcCount();
        current.gcMillis += gcMillis();
        current.tps = getServer().getTPS()[0];
        results.add(current);
        current = null;
    }

    private static long gcCount() {
        return ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(GarbageCollectorMXBean::getCollectionCount)
                .sum();
    }

    private static long gcMillis() {
        return ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(GarbageCollectorMXBean::getCollectionTime)
                .sum();
    }

    /** Per-stage costs on the server thread, warmed, 20,000 operations each (one tick per stage, outside phases). */
    private void stages() {
        SimulatedPlayer p = players.getFirst();
        SimulatedPlayer stranger = strangers.getFirst();
        byte[] frame = query(at(X, Y, Z), Revision.NONE);
        Message.Query decoded = (Message.Query) Codec.decode(frame, Direction.SERVERBOUND);
        Block block = world.getBlockAt(X, Y, Z);
        CompanionConfig config = CompanionConfig.defaults();
        Extracted extracted = TrialSpawnerReader.read(block, getServer().getServerTickManager());
        Message.Result result = new Message.Result(1, List.of(new Answer(0, Status.OK, extracted.revision(),
                extracted.data())));
        stage("1. Plugin message reception (Paper Messenger dispatch to a no-op listener)",
                () -> messenger.dispatchIncomingMessage(p.player, NOOP_CHANNEL, frame));
        stage("2. Early admission, no session (dispatch excluded: endpoint receive, dropped on the first byte)",
                () -> companion.endpoint().receive(stranger.player, frame, getServer().getCurrentTick()));
        stage("3. Protocol decoding of a query (Codec.decode)", () -> Codec.decode(frame, Direction.SERVERBOUND));
        stage("4. Security validation (PaperTargetChecks steps 4-8 on the loaded spawner)", () -> {
            PaperTargetChecks checks = new PaperTargetChecks(p.player, config);
            if (!(checks.inPlayerDimension(decoded.dimension()) && checks.isLoaded(decoded.target())
                    && checks.withinReach(decoded.target())
                    && checks.typeMatches(decoded.target(), TrialSpawnerCooldown.GRANT)
                    && checks.permitted(TrialSpawnerCooldown.GRANT))) {
                throw new IllegalStateException("validation failed in the stage benchmark");
            }
        });
        stage("5. Trial Spawner state lookup (TrialSpawnerReader.read)",
                () -> TrialSpawnerReader.read(block, getServer().getServerTickManager()));
        stage("6. Response encoding (Codec.encode of one RESULT)", () -> Codec.encode(result, Direction.CLIENTBOUND));
        stageLines.add("| 7. Packet sending (Player.sendPluginMessage) | Not measured: simulated players have no"
                + " connection; the real send needs real clients | - |");
        ringSize = 0;
    }

    private void stage(String name, Runnable op) {
        for (int i = 0; i < 20_000; i++) {
            op.run(); // warm-up
        }
        long allocated = THREADS.getCurrentThreadAllocatedBytes();
        long started = System.nanoTime();
        for (int i = 0; i < 20_000; i++) {
            op.run();
        }
        long nanos = System.nanoTime() - started;
        long bytes = THREADS.getCurrentThreadAllocatedBytes() - allocated;
        stageLines.add(String.format(Locale.ROOT, "| %s | %.0f | %.0f |", name, nanos / 20_000.0, bytes / 20_000.0));
    }

    /** Retained heap per negotiated session: 1,000 sessions, used heap after System.gc() (approximate). */
    private void memory() {
        List<SimulatedPlayer> many = new ArrayList<>();
        for (int i = 0; i < 1_000; i++) {
            many.add(new SimulatedPlayer("memory-" + i, getServer(), world, 0.5, Y, 0.5, this::sent));
        }
        players.forEach(p -> companion.endpoint().disconnect(p.id));
        long before = usedAfterGc();
        many.forEach(p -> companion.endpoint().receive(p.player, HELLO, getServer().getCurrentTick()));
        int sessions = companion.endpoint().sessionCount();
        long open = usedAfterGc();
        many.forEach(p -> companion.endpoint().disconnect(p.id));
        long after = usedAfterGc();
        memoryLine = String.format(Locale.ROOT, "Heap with %d sessions open: %+d bytes (%d bytes per session); after"
                + " disconnecting all: %+d bytes, %d sessions left (approximate: used heap after System.gc())",
                sessions, open - before, (open - before) / Math.max(1, sessions), after - before,
                companion.endpoint().sessionCount());
        ringSize = 0;
    }

    private static long usedAfterGc() {
        for (int i = 0; i < 3; i++) {
            System.gc();
        }
        Runtime r = Runtime.getRuntime();
        return r.totalMemory() - r.freeMemory();
    }

    // ---- report ----

    private static String percentiles(List<Long> values, double scale) {
        if (values.isEmpty()) {
            return "-";
        }
        long[] v = values.stream().mapToLong(Long::longValue).sorted().toArray();
        return String.format(Locale.ROOT, "%.1f / %.1f / %.1f / %.1f / %.1f",
                Arrays.stream(v).average().orElse(0) / scale, v[(int) (v.length * 0.50)] / scale,
                v[Math.min(v.length - 1, (int) (v.length * 0.95))] / scale,
                v[Math.min(v.length - 1, (int) (v.length * 0.99))] / scale, v[v.length - 1] / scale);
    }

    private static String perTick(List<Long> values) {
        long[] v = values.stream().mapToLong(Long::longValue).sorted().toArray();
        return String.format(Locale.ROOT, "%.1f / %.1f / %.1f", Arrays.stream(v).average().orElse(0) / 1e3,
                v[Math.min(v.length - 1, (int) (v.length * 0.99))] / 1e3, v[v.length - 1] / 1e3);
    }

    private static String serverTicks(List<Double> values) {
        if (values.isEmpty()) {
            return "-";
        }
        double[] v = values.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        return String.format(Locale.ROOT, "%.2f / %.2f / %.2f / %.2f", Arrays.stream(v).average().orElse(0),
                v[Math.min(v.length - 1, (int) (v.length * 0.95))], v[Math.min(v.length - 1, (int) (v.length * 0.99))],
                v[v.length - 1]);
    }

    private void report() {
        Runtime rt = Runtime.getRuntime();
        StringBuilder md = new StringBuilder("# Unified Server Paper SC4.1 benchmark (simulated players, real Paper)\n\n");
        md.append("- ").append(getServer().getName()).append(' ').append(getServer().getVersion()).append(", ")
                .append(getServer().getMinecraftVersion()).append('\n');
        md.append("- Java ").append(System.getProperty("java.runtime.version")).append(" (")
                .append(System.getProperty("java.vm.name")).append("), ").append(rt.availableProcessors())
                .append(" processors, max heap ").append(rt.maxMemory() >> 20).append(" MiB, ")
                .append(System.getProperty("os.name")).append(' ').append(System.getProperty("os.arch")).append('\n');
        md.append("- Frames enter through Paper's Messenger.dispatchIncomingMessage from simulated players (JDK proxies"
                + " of Player, never connected); the companion reads real trial spawners in a real world. Network"
                + " I/O, packet decoding, Paper's per-packet task and the real send are not measured.\n");
        md.append("- Wire bytes are estimated: frame bytes plus 21 bytes of custom-payload framing per packet.\n");
        md.append("- ").append(memoryLine).append("\n\n");
        md.append("| Phase | Ticks | Frames | Query µs mean / p50 / p95 / p99 / max | Companion µs per tick mean / p99 /"
                + " max | Server tick ms mean / p95 / p99 / max | TPS (1 min) | Alloc B/frame | Replies OK / 304 /"
                + " unavail / unsupp / BUSY / fail / welcome | Decoded queries / dropped / ignored | In / out B/s |"
                + " GC count / ms |\n");
        md.append("| --- | ---: | ---: | --- | --- | --- | ---: | ---: | --- | --- | --- | --- |\n");
        StringBuilder json = new StringBuilder("{\n  \"server\": \"").append(getServer().getVersion())
                .append("\",\n  \"java\": \"").append(System.getProperty("java.runtime.version"))
                .append("\",\n  \"phases\": [\n");
        for (int i = 0; i < results.size(); i++) {
            Stats s = results.get(i);
            double seconds = s.companion.size() / 20.0;
            long decoded = s.end.queries() - s.start.queries();
            long dropped = s.end.dropped() - s.start.dropped();
            long ignored = s.end.ignored() - s.start.ignored();
            md.append(String.format(Locale.ROOT, "| %s | %d | %d | %s | %s | %s | %.2f | %s | %d / %d / %d / %d / %d /"
                    + " %d / %d | %d / %d / %d | %.0f / %.0f | %d / %d |\n", s.name, s.companion.size(), s.frames,
                    percentiles(s.query, 1e3), perTick(s.companion), serverTicks(s.server), s.tps,
                    s.frames == 0 ? "-" : String.valueOf(s.alloc / s.frames), s.ok, s.notModified, s.unavailable,
                    s.unsupported, s.busy, s.failure, s.welcome, decoded, dropped, ignored, s.bytesIn / seconds,
                    s.bytesOut / seconds, s.gcCount, s.gcMillis));
            json.append(String.format(Locale.ROOT, "    {\"phase\": \"%s\", \"ticks\": %d, \"frames\": %d,"
                    + " \"queryMicros\": \"%s\", \"companionMicrosPerTick\": \"%s\", \"serverTickMs\": \"%s\","
                    + " \"tps\": %.2f, \"allocBytes\": %d, \"ok\": %d, \"busy\": %d, \"failure\": %d,"
                    + " \"decodedQueries\": %d, \"dropped\": %d, \"ignored\": %d}%s\n", s.name, s.companion.size(),
                    s.frames, percentiles(s.query, 1e3), perTick(s.companion), serverTicks(s.server), s.tps, s.alloc,
                    s.ok, s.busy, s.failure, decoded, dropped, ignored, i + 1 < results.size() ? "," : ""));
        }
        md.append("\n## Stages (warmed, server thread, 20,000 operations each)\n\n| Stage | ns per operation |"
                + " Bytes allocated per operation |\n| --- | ---: | ---: |\n");
        stageLines.forEach(l -> md.append(l).append('\n'));
        json.append("  ],\n  \"memory\": \"").append(memoryLine).append("\"\n}\n");
        String target = System.getProperty("unified.bench.report");
        try {
            Path path = Path.of(target);
            Files.createDirectories(path.getParent());
            Files.writeString(path, md, StandardCharsets.UTF_8);
            Files.writeString(Path.of(target.replaceAll("\\.md$", "") + ".json"), json, StandardCharsets.UTF_8);
            getSLF4JLogger().info("Benchmark report written to {}", path);
        } catch (Exception e) {
            getSLF4JLogger().error("Could not write the benchmark report", e);
        }
    }
}
