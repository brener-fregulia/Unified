package unified.spike.nativeffm;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;

/** The same operations as the native library, in plain Java: the correctness oracle and the benchmark baseline. */
public final class JvmReference {
    private JvmReference() {}

    public static long fnv1a64(byte[] data) {
        long hash = 0xcbf29ce484222325L;
        for (byte b : data) {
            hash ^= b & 0xff;
            hash *= 0x100000001b3L;
        }
        return hash;
    }

    /** Over native memory, so JVM and native can be compared on data that already lives off-heap. */
    public static long fnv1a64(MemorySegment data) {
        long hash = 0xcbf29ce484222325L;
        long size = data.byteSize();
        for (long i = 0; i < size; i++) {
            hash ^= data.get(ValueLayout.JAVA_BYTE, i) & 0xff;
            hash *= 0x100000001b3L;
        }
        return hash;
    }

    public static void luma(int[] argb, byte[] out) {
        for (int i = 0; i < argb.length; i++) {
            int p = argb[i];
            out[i] = (byte) ((54 * ((p >>> 16) & 0xff) + 183 * ((p >>> 8) & 0xff) + 19 * (p & 0xff)) >>> 8);
        }
    }
}
