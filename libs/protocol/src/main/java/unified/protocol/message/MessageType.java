package unified.protocol.message;

/**
 * Frame types of protocol V1 with their stable one-byte codes. Codes are never reused; {@code 0x20} is reserved for a
 * future INVALIDATE frame and is currently rejected as unknown, like every other unlisted code. {@code 0x21}, {@code
 * 0x22}, {@code 0x30} and {@code 0x31} are SC9.2's additive V1 extensions, each used only in a session that negotiated
 * its extension capability (administration specification §5).
 */
public enum MessageType {
    HELLO(0x01, true, false),
    WELCOME(0x02, false, true),
    VERSION_MISMATCH(0x03, false, true),
    QUERY(0x10, true, false),
    RESULT(0x11, false, true),
    BUSY(0x12, false, true),
    FAILURE(0x13, false, true),
    /** SC9.2 extension {@code unified:offer_changed}: the offer changed; send a new HELLO. */
    OFFER_CHANGED(0x21, false, true),
    /** SC9.2 extension {@code unified:schemas}: the schemas the client reads; declares the extensions it uses. */
    SCHEMAS(0x22, true, false),
    /** SC9.2 extension {@code unified:admin}: one typed administration request. */
    ADMIN_REQUEST(0x30, true, false),
    /** SC9.2 extension {@code unified:admin}: the answer to one administration request. */
    ADMIN_RESULT(0x31, false, true),
    /** Shulker Access (extension {@code unified:shulker_access}): a box token for the observed menu state. */
    SA_STATE_REQUEST(0x40, true, false),
    SA_STATE(0x41, false, true),
    /** Shulker Access: one bounded operation against the observed state. */
    SA_ACTION(0x42, true, false),
    SA_RESULT(0x43, false, true),
    /** SA3.5 extension {@code unified:shulker_spread}: the atomic even split, answered by an SA_RESULT. */
    SA_SPREAD(0x44, true, false),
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
