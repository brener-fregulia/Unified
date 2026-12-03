package unified.protocol;

/** What a capability can describe. Wire codes are stable and never reused. */
public enum TargetKind {
    BLOCK(1),
    ENTITY(2);

    private final int code;

    TargetKind(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static TargetKind byCode(int code) {
        for (TargetKind kind : values()) {
            if (kind.code == code) {
                return kind;
            }
        }
        throw new ProtocolException(ProtocolException.Reason.BAD_ENUM, "target kind " + code);
    }
}
