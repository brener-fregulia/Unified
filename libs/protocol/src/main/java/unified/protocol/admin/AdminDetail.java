package unified.protocol.admin;

import unified.protocol.ProtocolException;

/**
 * The {@code u8} detail after an {@code INVALID} status (administration specification §5.5). {@link #REQUEST_ID} is
 * SC9.2's addition for §5.6's "a lower, unremembered id is INVALID".
 */
public enum AdminDetail {
    TYPE(1),
    RANGE(2),
    CHOICE(3),
    FILE(4),
    REQUEST_ID(5);

    private final int code;

    AdminDetail(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static AdminDetail byCode(int code) {
        for (AdminDetail detail : values()) {
            if (detail.code == code) {
                return detail;
            }
        }
        throw new ProtocolException(ProtocolException.Reason.BAD_ENUM, "admin detail " + code);
    }
}
