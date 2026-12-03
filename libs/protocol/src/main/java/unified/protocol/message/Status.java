package unified.protocol.message;

import unified.protocol.ProtocolException;

/** The outcome of one capability in a RESULT. Codes are stable and never reused. */
public enum Status {
    /** Data and a revision follow. */
    OK(0),
    /** The data equals the client's known revision; nothing follows. */
    NOT_MODIFIED(1),
    /** Target missing, unloaded, replaced, out of reach or of the wrong type, or the provider had nothing. */
    UNAVAILABLE(2),
    /** Server policy or permission refuses this capability for this player. */
    DENIED(3),
    /** The capability index or schema was not negotiated in this session. */
    UNSUPPORTED(4);

    private final int code;

    Status(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static Status byCode(int code) {
        for (Status status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new ProtocolException(ProtocolException.Reason.BAD_ENUM, "status " + code);
    }
}
