package unified.protocol.shulker;

/** Fixed bounds of the Shulker Access extension (shulker-access-v1.md §8, Q-SA16: initial experimental ceilings). */
public final class ShulkerAccessLimits {
    public static final int SLOTS = 27;
    /** {@code inner} value for "the first fitting slots" (INSERT and QUICK_MOVE_IN). */
    public static final int AUTO_SLOT = 255;
    public static final int RATE = 20;
    public static final int BURST = 64;
    public static final int REMEMBERED = 16;
    /** Largest raw menu slot index accepted (a double chest has 90). */
    public static final int MAX_MENU_SLOT = 255;
    /** SA3.5 SWAP_PLAYER: vanilla's swap buttons 0-8 name a hotbar slot. */
    public static final int HOTBAR = 9;
    /** SA3.5 SWAP_PLAYER: vanilla's swap button for the offhand ({@code Inventory.SLOT_OFFHAND}). */
    public static final int OFFHAND_BUTTON = 40;
    /** SA3.5 SA_SPREAD: the 27 inner slots as a bit mask. */
    public static final int CELL_MASK = (1 << SLOTS) - 1;
    /** SA3.5 SA_SPREAD: player slots one spread may name (the player's 36 storage slots). */
    public static final int MAX_SPREAD_PLAYERS = 36;
    /** Vanilla state ids are masked to 15 bits. */
    public static final int STATE_MASK = 0x7FFF;
    /** Client: how long an operation may stay unconfirmed before it is "unknown" (never retried). */
    public static final long UNKNOWN_AFTER_NANOS = 5_000_000_000L;

    public static boolean expired(int issued, int now) {
        return Integer.compareUnsigned(now - issued, 600) >= 0;
    }

    private ShulkerAccessLimits() {
    }

    /** Whether state id {@code seen} is {@code target} or later, on vanilla's 15-bit wrapping counter. */
    public static boolean reached(int seen, int target) {
        int distance = (seen - target) & STATE_MASK;
        return distance < (STATE_MASK + 1) / 2;
    }
}
