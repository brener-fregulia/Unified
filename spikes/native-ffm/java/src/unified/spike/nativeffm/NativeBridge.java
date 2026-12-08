package unified.spike.nativeffm;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.NoSuchElementException;

/**
 * Java 25 FFM binding of {@code abi/unified_spike.h}, ABI version 1 (development-only, MDA0).
 *
 * <p>Ownership: the bridge owns the library (a shared {@link Arena}; closing it unloads the library), the native
 * context (destroyed in {@link #close()}) and a small scratch segment for out-parameters. Callers own every data
 * buffer. The bridge is confined to the thread that opened it, like a render-thread or client-thread feature would be.
 *
 * <p>Failure policy: a library that cannot be loaded, is denied native access, misses a symbol or has another ABI
 * yields {@link Unavailable} and never throws. An argument error from native code throws {@link NativeException}. A
 * native panic disables the bridge for the rest of the session.
 */
public final class NativeBridge implements AutoCloseable {
    public static final int EXPECTED_ABI = 1;

    public static final int OK = 0;
    public static final int ERR_NULL_ARGUMENT = 1;
    public static final int ERR_INVALID_ARGUMENT = 2;
    public static final int ERR_OVERFLOW = 3;
    public static final int ERR_BUFFER_TOO_SMALL = 4;
    public static final int ERR_ABI_MISMATCH = 5;
    public static final int ERR_PANIC = 100;

    /** Result of {@link #open}: either a usable bridge or the reason it is unavailable. */
    public sealed interface Load permits Loaded, Unavailable {}

    public record Loaded(NativeBridge bridge, long loadNanos) implements Load {}

    public record Unavailable(String reason) implements Load {}

    /** A status code other than OK returned by the library, with its last error message. */
    public static final class NativeException extends Exception {
        private static final long serialVersionUID = 1L;
        private final int status;

        NativeException(int status, String message) {
            super("status " + status + ": " + message);
            this.status = status;
        }

        public int status() {
            return status;
        }
    }

    private static final FunctionDescriptor ABI_VERSION = FunctionDescriptor.of(JAVA_INT);
    private static final FunctionDescriptor CREATE = FunctionDescriptor.of(JAVA_INT, JAVA_INT, ADDRESS);
    private static final FunctionDescriptor DESTROY = FunctionDescriptor.ofVoid(ADDRESS);
    private static final FunctionDescriptor OPERATIONS = FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS);
    private static final FunctionDescriptor ADD = FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT, JAVA_INT, ADDRESS);
    private static final FunctionDescriptor FNV = FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, JAVA_LONG, ADDRESS);
    private static final FunctionDescriptor LUMA =
        FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, JAVA_LONG, ADDRESS, JAVA_LONG);
    private static final FunctionDescriptor PANIC = FunctionDescriptor.of(JAVA_INT, ADDRESS);
    private static final FunctionDescriptor LAST_ERROR = FunctionDescriptor.of(JAVA_LONG, ADDRESS, JAVA_LONG);

    private final Arena library;
    private final Thread owner;
    private final MemorySegment context;
    private final MemorySegment scratch;
    private final MethodHandle destroy;
    private final MethodHandle operations;
    private final MethodHandle add;
    private final MethodHandle fnv;
    private final MethodHandle fnvCritical;
    private final MethodHandle luma;
    private final MethodHandle lumaCritical;
    private final MethodHandle panic;
    private final MethodHandle lastError;
    private boolean closed;
    private String disabled;

    private NativeBridge(Arena library, SymbolLookup lookup, MemorySegment context) {
        Linker linker = Linker.nativeLinker();
        // critical(true): short, non-blocking calls that may receive heap segments (no copy, GC held off meanwhile).
        Linker.Option critical = Linker.Option.critical(true);
        this.library = library;
        this.owner = Thread.currentThread();
        this.context = context;
        this.scratch = library.allocate(16, 8);
        this.destroy = linker.downcallHandle(lookup.findOrThrow("unified_spike_context_destroy"), DESTROY);
        this.operations = linker.downcallHandle(lookup.findOrThrow("unified_spike_context_operations"), OPERATIONS);
        this.add = linker.downcallHandle(lookup.findOrThrow("unified_spike_add_checked"), ADD);
        MemorySegment fnvSymbol = lookup.findOrThrow("unified_spike_fnv1a64");
        this.fnv = linker.downcallHandle(fnvSymbol, FNV);
        this.fnvCritical = linker.downcallHandle(fnvSymbol, FNV, critical);
        MemorySegment lumaSymbol = lookup.findOrThrow("unified_spike_luma");
        this.luma = linker.downcallHandle(lumaSymbol, LUMA);
        this.lumaCritical = linker.downcallHandle(lumaSymbol, LUMA, critical);
        this.panic = linker.downcallHandle(lookup.findOrThrow("unified_spike_debug_panic"), PANIC);
        this.lastError = linker.downcallHandle(lookup.findOrThrow("unified_spike_last_error"), LAST_ERROR);
    }

    /** Loads {@code library} by absolute path only, checks the ABI and creates a context. Never throws. */
    public static Load open(Path library) {
        return open(library, EXPECTED_ABI);
    }

    static Load open(Path library, int expectedAbi) {
        long start = System.nanoTime();
        Path absolute = library.toAbsolutePath().normalize();
        if (!Files.isRegularFile(absolute)) {
            return new Unavailable("library not found: " + absolute);
        }
        Arena arena = Arena.ofShared();
        try {
            SymbolLookup lookup = SymbolLookup.libraryLookup(absolute, arena);
            Linker linker = Linker.nativeLinker();
            MethodHandle version = linker.downcallHandle(lookup.findOrThrow("unified_spike_abi_version"), ABI_VERSION);
            int libraryAbi = (int) version.invokeExact();
            if (libraryAbi != expectedAbi) {
                arena.close();
                return new Unavailable("ABI mismatch: library " + libraryAbi + ", expected " + expectedAbi);
            }
            MethodHandle create = linker.downcallHandle(lookup.findOrThrow("unified_spike_context_create"), CREATE);
            MemorySegment out = arena.allocate(ADDRESS);
            int status = (int) create.invokeExact(expectedAbi, out);
            if (status != OK) {
                arena.close();
                return new Unavailable("context creation failed with status " + status);
            }
            NativeBridge bridge = new NativeBridge(arena, lookup, out.get(ADDRESS, 0));
            return new Loaded(bridge, System.nanoTime() - start);
        } catch (IllegalCallerException e) {
            arena.close();
            return new Unavailable("native access denied (" + e.getMessage() + "); the JVM needs "
                + "--enable-native-access for this code's module");
        } catch (IllegalArgumentException e) {
            arena.close();
            return new Unavailable("library could not be loaded: " + e.getMessage());
        } catch (NoSuchElementException e) {
            arena.close();
            return new Unavailable("missing symbol: " + e.getMessage());
        } catch (Throwable t) {
            arena.close();
            return new Unavailable("unexpected failure: " + t);
        }
    }

    public int addChecked(int a, int b) throws NativeException {
        usable();
        int status;
        try {
            status = (int) add.invokeExact(context, a, b, scratch);
        } catch (Throwable t) {
            throw fatal(t);
        }
        check(status);
        return scratch.get(JAVA_INT, 0);
    }

    /** Hash of native memory, or of a heap segment (passed through a critical downcall, without copying). */
    public long fnv1a64(MemorySegment data) throws NativeException {
        usable();
        int status;
        try {
            status = data.isNative()
                ? (int) fnv.invokeExact(context, data, data.byteSize(), scratch)
                : (int) fnvCritical.invokeExact(context, data, data.byteSize(), scratch);
        } catch (Throwable t) {
            throw fatal(t);
        }
        check(status);
        return scratch.get(JAVA_LONG, 0);
    }

    /** The naive path: copies the heap array into a fresh native segment on every call. */
    public long fnv1a64Copying(byte[] data) throws NativeException {
        try (Arena call = Arena.ofConfined()) {
            MemorySegment copy = call.allocate(Math.max(1, data.length));
            MemorySegment.copy(MemorySegment.ofArray(data), 0, copy, 0, data.length);
            return fnv1a64(copy.asSlice(0, data.length));
        }
    }

    /** Luma of {@code count} pixels into {@code out}; both native, or both heap (critical downcall). */
    public void luma(MemorySegment argb, long count, MemorySegment out) throws NativeException {
        usable();
        int status;
        try {
            status = argb.isNative() && out.isNative()
                ? (int) luma.invokeExact(context, argb, count, out, out.byteSize())
                : (int) lumaCritical.invokeExact(context, argb, count, out, out.byteSize());
        } catch (Throwable t) {
            throw fatal(t);
        }
        check(status);
    }

    public void luma(int[] argb, byte[] out) throws NativeException {
        luma(MemorySegment.ofArray(argb), argb.length, MemorySegment.ofArray(out));
    }

    public long operations() throws NativeException {
        usable();
        int status;
        try {
            status = (int) operations.invokeExact(context, scratch);
        } catch (Throwable t) {
            throw fatal(t);
        }
        check(status);
        return scratch.get(JAVA_LONG, 0);
    }

    /** Test hook: asks the library to panic. The bridge is disabled afterwards. */
    public void debugPanic() throws NativeException {
        usable();
        int status;
        try {
            status = (int) panic.invokeExact(context);
        } catch (Throwable t) {
            throw fatal(t);
        }
        check(status);
    }

    /** Raw call with a null data pointer and a non-zero length, to check native argument validation. */
    int rawFnvWithNullData(long length) {
        usable();
        try {
            return (int) fnv.invokeExact(context, MemorySegment.NULL, length, scratch);
        } catch (Throwable t) {
            throw fatal(t);
        }
    }

    public boolean isUsable() {
        return !closed && disabled == null;
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        owned();
        closed = true;
        try {
            destroy.invokeExact(context);
        } catch (Throwable t) {
            throw new IllegalStateException("destroy failed", t);
        } finally {
            library.close();
        }
    }

    private void owned() {
        if (Thread.currentThread() != owner) {
            throw new IllegalStateException("bridge is confined to thread " + owner.getName());
        }
    }

    private void usable() {
        owned();
        if (closed) {
            throw new IllegalStateException("bridge is closed");
        }
        if (disabled != null) {
            throw new IllegalStateException("bridge disabled: " + disabled);
        }
    }

    private void check(int status) throws NativeException {
        if (status == OK) {
            return;
        }
        String message = readLastError();
        if (status == ERR_PANIC) {
            disabled = message;
        }
        throw new NativeException(status, message);
    }

    private String readLastError() {
        try (Arena call = Arena.ofConfined()) {
            MemorySegment buffer = call.allocate(256);
            long length;
            try {
                length = (long) lastError.invokeExact(buffer, buffer.byteSize());
            } catch (Throwable t) {
                return "unreadable: " + t;
            }
            byte[] bytes = buffer.asSlice(0, Math.min(length, 255)).toArray(JAVA_BYTE);
            return new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    private IllegalStateException fatal(Throwable t) {
        disabled = "downcall failed: " + t;
        return new IllegalStateException(disabled, t);
    }
}
