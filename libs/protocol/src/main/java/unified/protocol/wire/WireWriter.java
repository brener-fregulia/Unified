package unified.protocol.wire;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.UUID;
import unified.protocol.NamespacedId;
import unified.protocol.ProtocolException;
import unified.protocol.ProtocolException.Reason;
import unified.protocol.ProtocolLimits;

/**
 * Writes protocol V1 primitives into a buffer that never grows past its limit. The buffer starts small and grows on
 * demand, because most frames are a few dozen bytes and the limit is up to 4 KiB (SC3 measured ~4 KiB allocated per
 * reply with a buffer of the full limit). Encodings match Minecraft's
 * {@code FriendlyByteBuf} for the same types (VarInt, big-endian int and long, UUID as two longs, UTF-8 string with a
 * VarInt byte length), so a Paper {@code byte[]} and a Fabric payload carry identical bytes.
 */
public final class WireWriter {
    static final int INITIAL_CAPACITY = 64;

    private final int limit;
    private byte[] buffer;
    private int size;

    public WireWriter(int limit) {
        this.limit = limit;
        this.buffer = new byte[Math.min(limit, INITIAL_CAPACITY)];
    }

    private void need(int bytes) {
        if (bytes > limit - size) {
            throw new ProtocolException(Reason.TOO_LARGE, "frame exceeds " + limit + " bytes");
        }
        if (bytes > buffer.length - size) {
            buffer = Arrays.copyOf(buffer, (int) Math.min(limit, Math.max(size + (long) bytes, 2L * buffer.length)));
        }
    }

    public WireWriter u8(int value) {
        if (value < 0 || value > 0xFF) {
            throw new ProtocolException(Reason.BAD_VALUE, "u8 " + value);
        }
        need(1);
        buffer[size++] = (byte) value;
        return this;
    }

    public WireWriter bool(boolean value) {
        return u8(value ? 1 : 0);
    }

    /** A non-negative int as a minimal VarInt (1 to 5 bytes). */
    public WireWriter varint(int value) {
        if (value < 0) {
            throw new ProtocolException(Reason.BAD_VARINT, "negative " + value);
        }
        do {
            int bits = value & 0x7F;
            value >>>= 7;
            u8(value != 0 ? bits | 0x80 : bits);
        } while (value != 0);
        return this;
    }

    public WireWriter i32(int value) {
        need(4);
        for (int shift = 24; shift >= 0; shift -= 8) {
            buffer[size++] = (byte) (value >>> shift);
        }
        return this;
    }

    public WireWriter i64(long value) {
        need(8);
        for (int shift = 56; shift >= 0; shift -= 8) {
            buffer[size++] = (byte) (value >>> shift);
        }
        return this;
    }

    public WireWriter uuid(UUID value) {
        return i64(value.getMostSignificantBits()).i64(value.getLeastSignificantBits());
    }

    /** A UTF-8 string of at most {@code maxBytes} encoded bytes. */
    public WireWriter string(String value, int maxBytes) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > maxBytes) {
            throw new ProtocolException(Reason.BAD_LENGTH, "string of " + bytes.length + " bytes");
        }
        return bytes(bytes, maxBytes);
    }

    public WireWriter id(NamespacedId id) {
        return string(id.toString(), ProtocolLimits.MAX_ID_BYTES);
    }

    /** A VarInt length followed by the bytes, at most {@code maxBytes}. */
    public WireWriter bytes(byte[] value, int maxBytes) {
        if (value.length > maxBytes) {
            throw new ProtocolException(Reason.BAD_LENGTH, value.length + " bytes");
        }
        varint(value.length);
        need(value.length);
        System.arraycopy(value, 0, buffer, size, value.length);
        size += value.length;
        return this;
    }

    public int size() {
        return size;
    }

    public byte[] toByteArray() {
        return Arrays.copyOf(buffer, size);
    }
}
