package unified.protocol.shulker;

import unified.protocol.ProtocolException;

/** Shulker Access operations (shulker-access-protocol-v1-draft.md §2.1). Codes are stable and never reused. */
public enum ShulkerOp {
    /** Inner slot → cursor ({@link ShulkerAmount} all or half). */
    EXTRACT(1),
    /** Cursor → inner slot, or the first fitting slots for {@link ShulkerAccessLimits#AUTO_SLOT} (all or one). */
    INSERT(2),
    /** Cursor ↔ inner slot. */
    SWAP(3),
    /** Inner slot → the player's inventory section, vanilla quick-move order. */
    QUICK_MOVE_OUT(4),
    /** A parent slot → the first fitting inner slots. */
    QUICK_MOVE_IN(5),
    /**
     * SA3.5 (extension {@code unified:shulker_player_swap}): inner slot ↔ the player's hotbar slot 0–8 or offhand
     * (40), named in {@code other} like vanilla's swap button. Code 6 stays reserved for SORT.
     */
    SWAP_PLAYER(7);

    private final int code;

    ShulkerOp(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static ShulkerOp byCode(int code) {
        for (ShulkerOp op : values()) {
            if (op.code == code) return op;
        }
        throw new ProtocolException(ProtocolException.Reason.BAD_ENUM, "shulker op " + code);
    }
}
