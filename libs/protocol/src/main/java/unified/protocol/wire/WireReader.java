package unified.protocol.wire;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import unified.protocol.NamespacedId;
import unified.protocol.ProtocolException;
import unified.protocol.ProtocolException.Reason;
import unified.protocol.ProtocolLimits;

/**
 * Reads protocol V1 primitives from one frame. Every length and count is checked against both its protocol maximum
 * and the bytes actually remaining before anything is allocated, so a hostile length can never cause a large
 * allocation. VarInts must be minimal and non-negative, booleans 0 or 1, strings valid UTF-8.
 */
public final class WireReader {
    private final byte[] data;
    private int position;

    public WireReader(byte[] data) {
        this.data = data;
    }

    public int remaining() {
        return data.length - position;
    }

    private void need(int bytes) {
        if (bytes > remaining()) {
            throw new ProtocolException(Reason.TRUNCATED, "needs " + bytes + " more bytes");
        }
    }

    public int u8() {
        need(1);
        return data[position++] & 0xFF;
    }

    public boolean bool() {
        int value = u8();
        if (value > 1) {
            throw new ProtocolException(Reason.BAD_ENUM, "boolean " + value);
        }
        return value == 1;
    }

    /** A minimal, non-negative VarInt of at most 5 bytes. */
    public int varint() {
        int value = 0;
        for (int i = 0; i < 5; i++) {
            int b = u8();
            if (i == 4 && (b & 0xF8) != 0) {
                throw new ProtocolException(Reason.BAD_VARINT, "out of range");
            }
            value |= (b & 0x7F) << (7 * i);
            if ((b & 0x80) == 0) {
                if (b == 0 && i > 0) {
                    throw new ProtocolException(Reason.BAD_VARINT, "overlong");
                }
                return value;
            }
        }
        throw new ProtocolException(Reason.BAD_VARINT, "too long");
    }

    public int i32() {
        need(4);
        int value = 0;
        for (int i = 0; i < 4; i++) {
            value = (value << 8) | (data[position++] & 0xFF);
        }
        return value;
    }

    public long i64() {
        need(8);
        long value = 0;
        for (int i = 0; i < 8; i++) {
            value = (value << 8) | (data[position++] & 0xFF);
        }
        return value;
    }

    public UUID uuid() {
        return new UUID(i64(), i64());
    }

    /** A length, checked against {@code max} and the remaining bytes before use. */
    private int length(int max) {
        int length = varint();
        if (length > max) {
            throw new ProtocolException(Reason.BAD_LENGTH, length + " > " + max);
        }
        need(length);
        return length;
    }

    public String string(int maxBytes) {
        int length = length(maxBytes);
        try {
            String value = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(data, position, length))
                    .toString();
            position += length;
            return value;
        } catch (CharacterCodingException e) {
            throw new ProtocolException(Reason.BAD_STRING, "invalid UTF-8");
        }
    }

    public NamespacedId id() {
        return NamespacedId.parse(string(ProtocolLimits.MAX_ID_BYTES));
    }

    public byte[] bytes(int maxBytes) {
        int length = length(maxBytes);
        byte[] value = new byte[length];
        System.arraycopy(data, position, value, 0, length);
        position += length;
        return value;
    }

    /**
     * A list count of at most {@code max}, also bounded by the remaining bytes divided by the smallest encoded item,
     * so a hostile count cannot reserve memory for items that are not there.
     */
    public int count(int max, int minItemBytes) {
        int count = varint();
        if (count > max) {
            throw new ProtocolException(Reason.TOO_MANY, count + " > " + max);
        }
        if ((long) count * minItemBytes > remaining()) {
            throw new ProtocolException(Reason.TRUNCATED, count + " items cannot fit");
        }
        return count;
    }

    /** Rejects trailing bytes: V1 frames have no optional trailing fields. */
    public void end() {
        if (remaining() != 0) {
            throw new ProtocolException(Reason.TRAILING_BYTES, remaining() + " bytes");
        }
    }
}
