package unified.protocol.admin;

import unified.protocol.ProtocolException;

/** {@code ADMIN_RESULT} statuses (administration specification §5.5). Codes are never reused. */
public enum AdminStatus {
    OK(0),
    /** No permission; no values follow. */
    DENIED(1),
    /** Followed by a {@code u8} detail ({@link AdminDetail}). */
    INVALID(2),
    /** The base revision is stale; the header carries the current one. */
    CONFLICT(3),
    /** Admin rate limit or server budget; retry later. */
    BUSY(4),
    UNKNOWN_KEY(5),
    UNSUPPORTED_OPERATION(6),
    /** Persisted; applies at the next start. */
    RESTART_REQUIRED(7),
    /** Nothing changed (write failed, or apply rolled back). */
    FAILED(8);

    private final int code;

    AdminStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static AdminStatus byCode(int code) {
        for (AdminStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new ProtocolException(ProtocolException.Reason.BAD_ENUM, "admin status " + code);
    }
}
