package unified.protocol.shulker;

import unified.protocol.ProtocolException;

/** How much an operation moves; the server computes exact counts, the client never sends one. */
public enum ShulkerAmount {
    ALL(0),
    ONE(1),
    /** Half, rounded up (vanilla right-click pickup). */
    HALF(2);

    private final int code;

    ShulkerAmount(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static ShulkerAmount byCode(int code) {
        for (ShulkerAmount a : values()) {
            if (a.code == code) return a;
        }
        throw new ProtocolException(ProtocolException.Reason.BAD_ENUM, "shulker amount " + code);
    }
}
