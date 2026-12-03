package unified.protocol.message;

import unified.protocol.ProtocolException;

/** Bounded error codes. No free text crosses the wire, so errors cannot leak server details. */
public enum FailureCode {
    /** A frame from this session could not be decoded. */
    MALFORMED(1),
    /** The server closed or never had a session for this player; the client must stop querying until it rejoins. */
    NOT_NEGOTIATED(2),
    /** The server failed internally while answering; the client falls back to client-only information. */
    INTERNAL(3);

    private final int code;

    FailureCode(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static FailureCode byCode(int code) {
        for (FailureCode failure : values()) {
            if (failure.code == code) {
                return failure;
            }
        }
        throw new ProtocolException(ProtocolException.Reason.BAD_ENUM, "failure " + code);
    }
}
