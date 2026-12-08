package unified.spike.nativeffm;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * A small, dependency-free benchmark (JMH needs approval). Each case is warmed for a fixed time, then measured in
 * {@link #ITERATIONS} timed iterations; one JVM run is one fork. {@code run.sh bench} starts several forks and calls
 * {@code aggregate} to print, per case, the median over forks of each fork's median, with the fork range.
 *
 * <pre>java ... SpikeBenchmark fork &lt;library&gt; &lt;output.tsv&gt;
 * java ... SpikeBenchmark aggregate &lt;fork.tsv&gt;...</pre>
 */
public final class SpikeBenchmark {
    private static final long WARMUP_NANOS = 1_000_000_000L;
    private static final long ITERATION_NANOS = 200_000_000L;
    private static final int ITERATIONS = 10;
    static volatile long sink;

    private interface Op {
        long run() throws Exception;
    }

    public static void main(String[] args) throws Exception {
        if (args[0].equals("aggregate")) {
            aggregate(args);
        } else {
            fork(Path.of(args[1]), Path.of(args[2]));
        }
    }

    private static void fork(Path library, Path output) throws Exception {
        long t0 = System.nanoTime();
        NativeBridge.Load load = NativeBridge.open(library);
        if (!(load instanceof NativeBridge.Loaded(NativeBridge bridge, long loadNanos))) {
            throw new IllegalStateException(((NativeBridge.Unavailable) load).reason());
        }
        List<String> rows = new ArrayList<>();
        rows.add(row("load", "first open (dlopen, lookups, context)", loadNanos));
        rows.add(row("load", "first open incl. FFM class init", System.nanoTime() - t0));

        // Per-call overhead: the smallest operation, called once per op.
        int[] a = {0};
        rows.add(measure("call", "jvm Math.addExact", () -> Math.addExact(a[0]++ & 0xffff, 3)));
        rows.add(measure("call", "ffm add_checked", () -> bridge.addChecked(a[0]++ & 0xffff, 3)));

        SplittableRandom random = new SplittableRandom(1);
        try (Arena arena = Arena.ofConfined()) {
            for (int size : new int[] {64, 4096, 262_144, 16 << 20}) {
                byte[] heap = new byte[size];
                random.nextBytes(heap);
                MemorySegment off = arena.allocate(size);
                MemorySegment.copy(MemorySegment.ofArray(heap), 0, off, 0, size);
                MemorySegment heapSegment = MemorySegment.ofArray(heap);
                String group = "fnv1a64 " + size + " B";
                rows.add(measure(group, "jvm byte[]", () -> JvmReference.fnv1a64(heap)));
                rows.add(measure(group, "jvm off-heap segment", () -> JvmReference.fnv1a64(off)));
                rows.add(measure(group, "ffm off-heap (no copy)", () -> bridge.fnv1a64(off)));
                rows.add(measure(group, "ffm heap critical (no copy)", () -> bridge.fnv1a64(heapSegment)));
                rows.add(measure(group, "ffm copy per call", () -> bridge.fnv1a64Copying(heap)));
            }
            for (int count : new int[] {256 * 256, 2048 * 2048}) {
                int[] pixels = random.ints(count).toArray();
                byte[] out = new byte[count];
                MemorySegment in = arena.allocateFrom(ValueLayout.JAVA_INT, pixels);
                MemorySegment dst = arena.allocate(count);
                String group = "luma " + count + " px";
                rows.add(measure(group, "jvm int[]", () -> {
                    JvmReference.luma(pixels, out);
                    return out[count - 1];
                }));
                rows.add(measure(group, "ffm off-heap (no copy)", () -> {
                    bridge.luma(in, count, dst);
                    return 0;
                }));
                rows.add(measure(group, "ffm heap critical (no copy)", () -> {
                    bridge.luma(pixels, out);
                    return out[count - 1];
                }));
            }
        }
        bridge.close();
        Files.write(output, rows);
    }

    private static String row(String group, String variant, long nanos) {
        return group + "\t" + variant + "\t" + nanos;
    }

    /** Runs {@code op} repeatedly; returns the median nanoseconds per operation over the timed iterations. */
    private static String measure(String group, String variant, Op op) throws Exception {
        long acc = 0;
        long end = System.nanoTime() + WARMUP_NANOS;
        long batch = 1;
        while (System.nanoTime() < end) {
            for (long i = 0; i < batch; i++) {
                acc += op.run();
            }
            batch = Math.min(batch * 2, 1 << 20);
        }
        // Size a batch so one iteration lasts about ITERATION_NANOS.
        long probeStart = System.nanoTime();
        long probe = 0;
        while (System.nanoTime() - probeStart < 20_000_000L) {
            acc += op.run();
            probe++;
        }
        long perIteration = Math.max(1, probe * ITERATION_NANOS / 20_000_000L);
        double[] samples = new double[ITERATIONS];
        for (int it = 0; it < ITERATIONS; it++) {
            long start = System.nanoTime();
            for (long i = 0; i < perIteration; i++) {
                acc += op.run();
            }
            samples[it] = (double) (System.nanoTime() - start) / perIteration;
        }
        sink = acc;
        java.util.Arrays.sort(samples);
        double median = (samples[ITERATIONS / 2 - 1] + samples[ITERATIONS / 2]) / 2;
        return group + "\t" + variant + "\t" + median;
    }

    private static void aggregate(String[] files) throws IOException {
        Map<String, List<Double>> byCase = new LinkedHashMap<>();
        for (int i = 1; i < files.length; i++) {
            for (String line : Files.readAllLines(Path.of(files[i]))) {
                String[] f = line.split("\t");
                byCase.computeIfAbsent(f[0] + "\t" + f[1], k -> new ArrayList<>()).add(Double.parseDouble(f[2]));
            }
        }
        System.out.println("| Case | Variant | Median ns/op | Fork range | Forks |");
        System.out.println("| --- | --- | ---: | --- | ---: |");
        byCase.forEach((key, values) -> {
            values.sort(Double::compare);
            int n = values.size();
            double median = n % 2 == 1 ? values.get(n / 2) : (values.get(n / 2 - 1) + values.get(n / 2)) / 2;
            String[] k = key.split("\t");
            System.out.printf("| %s | %s | %s | %s – %s | %d |%n", k[0], k[1], format(median), format(values.get(0)),
                format(values.get(n - 1)), n);
        });
    }

    private static String format(double nanos) {
        if (nanos >= 1_000_000) {
            return String.format("%.2f ms", nanos / 1_000_000);
        }
        if (nanos >= 1_000) {
            return String.format("%.2f µs", nanos / 1_000);
        }
        return String.format("%.1f ns", nanos);
    }
}
