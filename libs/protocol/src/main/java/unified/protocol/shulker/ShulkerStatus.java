package unified.protocol.shulker;

import unified.protocol.ProtocolException;

/** Statuses of {@code SA_STATE} and {@code SA_RESULT}. Every non-{@code OK} status means nothing was written. */
public enum ShulkerStatus {
    OK(0),
    /** Not authorized now (permission, policy, owner only, or a fault disabled the session). */
    DENIED(1),
    /** Followed by a {@link ShulkerDetail} code. */
    INVALID(2),
    /** The state the client observed is not the server's state now. */
    STALE(3),
    /** Rate limit or server budget; never remembered, the same id may be retried by the user. */
    BUSY(4),
    /** Not offered now (provider off or no backend). */
    UNAVAILABLE(5),
    /**
     * A write failed and could not be proven undone (rollback or read-back failed). The server resent the true menu
     * state and disabled Shulker Access for the session; the client shows the vanilla state and stops.
     */
    FAULT(6);

    private final int code;

    ShulkerStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static ShulkerStatus byCode(int code) {
        for (ShulkerStatus s : values()) {
            if (s.code == code) return s;
        }
        throw new ProtocolException(ProtocolException.Reason.BAD_ENUM, "shulker status " + code);
    }
}
