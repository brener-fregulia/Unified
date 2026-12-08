package unified.spike.nativeffm;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Deterministic tests of the bridge against {@link JvmReference} (no JUnit: the spike adds no dependency).
 *
 * <pre>java --enable-native-access=ALL-UNNAMED -cp out unified.spike.nativeffm.SpikeTests &lt;library&gt; [rust|c]
 * java --illegal-native-access=deny -cp out unified.spike.nativeffm.SpikeTests &lt;library&gt; denied</pre>
 */
public final class SpikeTests {
    private static final List<String> failures = new ArrayList<>();
    private static int passed;

    public static void main(String[] args) throws Exception {
        Path library = Path.of(args[0]);
        String mode = args.length > 1 ? args[1] : "c";
        if (mode.equals("denied")) {
            deniedAccessIsUnavailable(library);
        } else {
            run(library, mode.equals("rust"));
        }
        System.out.printf("%d passed, %d failed%n", passed, failures.size());
        failures.forEach(f -> System.out.println("FAIL " + f));
        System.exit(failures.isEmpty() ? 0 : 1);
    }

    private static void run(Path library, boolean rust) throws Exception {
        NativeBridge bridge = open(library);
        smallOperation(bridge);
        fnvMatchesJvm(bridge);
        lumaMatchesJvm(bridge);
        nativeArgumentErrors(bridge);
        operationsAreCounted(bridge);
        wrongThreadIsRejected(bridge);
        bridge.close();
        bridge.close();
        expectIllegalState("use after close", () -> bridge.addChecked(1, 1));

        panicDisablesTheBridge(library, rust);
        unavailableCases(library);
    }

    private static NativeBridge open(Path library) {
        NativeBridge.Load load = NativeBridge.open(library);
        if (load instanceof NativeBridge.Loaded(NativeBridge bridge, long nanos)) {
            check("loads in a bounded time", nanos > 0 && nanos < 5_000_000_000L, "load " + nanos + " ns");
            return bridge;
        }
        throw new AssertionError("library unavailable: " + ((NativeBridge.Unavailable) load).reason());
    }

    private static void smallOperation(NativeBridge bridge) throws Exception {
        check("add 2 + 3", bridge.addChecked(2, 3) == 5, "");
        check("add -7 + 7", bridge.addChecked(-7, 7) == 0, "");
        try {
            bridge.addChecked(Integer.MAX_VALUE, 1);
            check("overflow throws", false, "no exception");
        } catch (NativeBridge.NativeException e) {
            check("overflow status", e.status() == NativeBridge.ERR_OVERFLOW, e.getMessage());
            check("overflow message", e.getMessage().contains("int32 overflow"), e.getMessage());
        }
        check("usable after an argument error", bridge.isUsable(), "");
    }

    private static void fnvMatchesJvm(NativeBridge bridge) throws Exception {
        check("fnv empty", bridge.fnv1a64(MemorySegment.ofArray(new byte[0])) == 0xcbf29ce484222325L, "");
        check("fnv 'a'", bridge.fnv1a64Copying("a".getBytes(StandardCharsets.US_ASCII)) == 0xaf63dc4c8601ec8cL, "");
        check("fnv 'foobar'",
            bridge.fnv1a64Copying("foobar".getBytes(StandardCharsets.US_ASCII)) == 0x85944171f73967e8L, "");
        SplittableRandom random = new SplittableRandom(26_03);
        for (int size : new int[] {1, 7, 64, 4096, 65_537, 1 << 20}) {
            byte[] data = new byte[size];
            random.nextBytes(data);
            long expected = JvmReference.fnv1a64(data);
            check("fnv heap/critical " + size, bridge.fnv1a64(MemorySegment.ofArray(data)) == expected, "");
            check("fnv copying " + size, bridge.fnv1a64Copying(data) == expected, "");
            try (Arena arena = Arena.ofConfined()) {
                MemorySegment off = arena.allocate(size);
                MemorySegment.copy(MemorySegment.ofArray(data), 0, off, 0, size);
                check("fnv off-heap " + size, bridge.fnv1a64(off) == expected, "");
                check("jvm off-heap " + size, JvmReference.fnv1a64(off) == expected, "");
            }
        }
    }

    private static void lumaMatchesJvm(NativeBridge bridge) throws Exception {
        int[] extremes = {0xff000000, 0xffffffff, 0xffff0000, 0x0000ff00};
        byte[] out = new byte[4];
        bridge.luma(extremes, out);
        check("luma extremes", (out[0] & 0xff) == 0 && (out[1] & 0xff) == 255 && (out[2] & 0xff) == 53
            && (out[3] & 0xff) == 182, java.util.Arrays.toString(out));
        SplittableRandom random = new SplittableRandom(9070);
        for (int count : new int[] {1, 255, 65_536, 1 << 20}) {
            int[] pixels = random.ints(count).toArray();
            byte[] expected = new byte[count];
            JvmReference.luma(pixels, expected);
            byte[] actual = new byte[count];
            bridge.luma(pixels, actual);
            check("luma heap " + count, java.util.Arrays.equals(expected, actual), "");
            try (Arena arena = Arena.ofConfined()) {
                MemorySegment in = arena.allocateFrom(ValueLayout.JAVA_INT, pixels);
                MemorySegment dst = arena.allocate(count);
                bridge.luma(in, count, dst);
                check("luma off-heap " + count, java.util.Arrays.equals(expected, dst.toArray(ValueLayout.JAVA_BYTE)), "");
            }
        }
    }

    private static void nativeArgumentErrors(NativeBridge bridge) {
        check("null data rejected natively", bridge.rawFnvWithNullData(5) == NativeBridge.ERR_NULL_ARGUMENT, "");
        try {
            bridge.luma(new int[10], new byte[5]);
            check("small output buffer throws", false, "no exception");
        } catch (NativeBridge.NativeException e) {
            check("small output buffer status", e.status() == NativeBridge.ERR_BUFFER_TOO_SMALL, e.getMessage());
        }
        check("usable after argument errors", bridge.isUsable(), "");
    }

    private static void operationsAreCounted(NativeBridge bridge) throws Exception {
        long before = bridge.operations();
        bridge.addChecked(1, 1);
        bridge.fnv1a64Copying(new byte[3]);
        check("context counts operations", bridge.operations() == before + 2, "");
    }

    private static void wrongThreadIsRejected(NativeBridge bridge) throws InterruptedException {
        AtomicReference<Throwable> error = new AtomicReference<>();
        Thread other = new Thread(() -> {
            try {
                bridge.addChecked(1, 2);
            } catch (Throwable t) {
                error.set(t);
            }
        });
        other.start();
        other.join();
        check("other thread rejected", error.get() instanceof IllegalStateException, String.valueOf(error.get()));
    }

    private static void panicDisablesTheBridge(Path library, boolean rust) {
        NativeBridge bridge = open(library);
        try {
            bridge.debugPanic();
            check("panic reported", false, "no exception");
        } catch (NativeBridge.NativeException e) {
            check("panic status", e.status() == NativeBridge.ERR_PANIC, e.getMessage());
            if (rust) {
                check("real panic message", e.getMessage().contains("panic: requested by test"), e.getMessage());
            }
        }
        check("disabled after panic", !bridge.isUsable(), "");
        expectIllegalState("call after panic", () -> bridge.addChecked(1, 1));
        bridge.close();
        check("JVM alive after panic", true, "");
    }

    private static void unavailableCases(Path library) throws Exception {
        expectUnavailable("missing library", NativeBridge.open(library.resolveSibling("does-not-exist.so")),
            "library not found");
        Path garbage = Files.createTempFile(library.toAbsolutePath().getParent(), "not-a-library", ".so");
        try {
            Files.writeString(garbage, "not a shared library");
            expectUnavailable("not a library", NativeBridge.open(garbage), "could not be loaded");
        } finally {
            Files.deleteIfExists(garbage);
        }
        expectUnavailable("ABI mismatch", NativeBridge.open(library, NativeBridge.EXPECTED_ABI + 1), "ABI mismatch");
        // The library must still load normally after a mismatch closed its arena.
        open(library).close();
    }

    private static void deniedAccessIsUnavailable(Path library) {
        expectUnavailable("native access denied", NativeBridge.open(library), "native access denied");
    }

    private interface Call {
        void run() throws Exception;
    }

    private static void expectIllegalState(String name, Call call) {
        try {
            call.run();
            check(name, false, "no exception");
        } catch (IllegalStateException e) {
            check(name, true, "");
        } catch (Exception e) {
            check(name, false, e.toString());
        }
    }

    private static void expectUnavailable(String name, NativeBridge.Load load, String reason) {
        if (load instanceof NativeBridge.Unavailable(String why)) {
            check(name, why.contains(reason), why);
            System.out.println("  " + name + ": " + why);
        } else {
            ((NativeBridge.Loaded) load).bridge().close();
            check(name, false, "loaded");
        }
    }

    private static void check(String name, boolean ok, String detail) {
        if (ok) {
            passed++;
        } else {
            failures.add(name + (detail.isEmpty() ? "" : " — " + detail));
        }
    }
}
