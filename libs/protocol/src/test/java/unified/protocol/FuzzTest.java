package unified.protocol;

import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;

/**
 * Hostile input never escapes as anything but {@link ProtocolException}: random frames and single-byte mutations,
 * truncations and extensions of every valid vector. Deterministic seed.
 */
class FuzzTest {
    private static void decodeSafely(byte[] frame, Direction direction) {
        try {
            Codec.decode(frame, direction);
        } catch (ProtocolException expected) {
            // rejected cleanly
        } catch (RuntimeException e) {
            fail("unexpected " + e + " for " + java.util.HexFormat.of().formatHex(frame), e);
        }
    }

    @Test
    void randomFramesOnlyFailWithProtocolExceptions() {
        SplittableRandom random = new SplittableRandom(26_3);
        for (int i = 0; i < 20_000; i++) {
            byte[] frame = new byte[random.nextInt(0, 300)];
            for (int b = 0; b < frame.length; b++) {
                frame[b] = (byte) random.nextInt(256);
            }
            if (frame.length > 0) {
                int[] types = {0x01, 0x02, 0x03, 0x10, 0x11, 0x12, 0x13, 0x7F};
                frame[0] = (byte) types[random.nextInt(types.length)];
            }
            decodeSafely(frame, Direction.SERVERBOUND);
            decodeSafely(frame, Direction.CLIENTBOUND);
        }
    }

    @Test
    void mutatedVectorsOnlyFailWithProtocolExceptions() throws IOException {
        SplittableRandom random = new SplittableRandom(42);
        List<VectorsTest.Vector> vectors = VectorsTest.vectors();
        for (VectorsTest.Vector v : vectors) {
            if (!v.valid() || !v.direction().endsWith("BOUND")) {
                continue;
            }
            Direction direction = Direction.valueOf(v.direction());
            byte[] bytes = v.bytes();
            for (int cut = 0; cut <= bytes.length; cut++) {
                decodeSafely(java.util.Arrays.copyOf(bytes, cut), direction);
            }
            for (int i = 0; i < 2_000; i++) {
                byte[] mutated = bytes.clone();
                mutated[random.nextInt(mutated.length)] = (byte) random.nextInt(256);
                decodeSafely(mutated, direction);
                decodeSafely(java.util.Arrays.copyOf(mutated, mutated.length + 1), direction);
            }
        }
    }
}
