package unified.protocol;

/**
 * A frame or value that violates protocol V1. Unchecked and without a stack trace: hostile input is expected, and the
 * reason is all a receiver needs (count it, discard the frame).
 */
public final class ProtocolException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    /** Why a frame or value was rejected. */
    public enum Reason {
        TOO_LARGE,
        TRUNCATED,
        TRAILING_BYTES,
        BAD_LENGTH,
        BAD_VARINT,
        BAD_ENUM,
        UNKNOWN_TYPE,
        WRONG_DIRECTION,
        TOO_MANY,
        DUPLICATE,
        BAD_ID,
        BAD_STRING,
        BAD_UUID,
        BAD_TARGET,
        BAD_REQUEST_ID,
        BAD_VERSION,
        BAD_VALUE
    }

    private final Reason reason;

    public ProtocolException(Reason reason, String detail) {
        super(reason + ": " + detail, null, false, false);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
