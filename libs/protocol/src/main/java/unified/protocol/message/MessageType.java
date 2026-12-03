package unified.protocol.message;

/**
 * Frame types of protocol V1 with their stable one-byte codes. Codes are never reused; {@code 0x20} is reserved for a
 * future INVALIDATE frame and is currently rejected as unknown, like every other unlisted code.
 */
public enum MessageType {
    HELLO(0x01, true, false),
    WELCOME(0x02, false, true),
    VERSION_MISMATCH(0x03, false, true),
    QUERY(0x10, true, false),
    RESULT(0x11, false, true),
    BUSY(0x12, false, true),
    FAILURE(0x13, false, true),
    BYE(0x7F, true, true);

    /** Cached: {@code values()} copies the array on every call, and this runs once per decoded frame. */
    private static final MessageType[] VALUES = values();

    private final int code;
    private final boolean serverbound;
    private final boolean clientbound;

    MessageType(int code, boolean serverbound, boolean clientbound) {
        this.code = code;
        this.serverbound = serverbound;
        this.clientbound = clientbound;
    }

    public int code() {
        return code;
    }

    public boolean allowed(Direction direction) {
        return direction == Direction.SERVERBOUND ? serverbound : clientbound;
    }

    /** The type for a code, or {@code null} for an unknown or reserved code. */
    public static MessageType byCode(int code) {
        for (MessageType type : VALUES) {
            if (type.code == code) {
                return type;
            }
        }
        return null;
    }
}
