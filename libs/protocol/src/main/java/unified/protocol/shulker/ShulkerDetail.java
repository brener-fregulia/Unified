package unified.protocol.shulker;

/** Detail codes after {@link ShulkerStatus#INVALID} (0 for every other status). */
public final class ShulkerDetail {
    public static final int NONE = 0;
    public static final int FRAME = 1;
    public static final int SLOT = 2;
    public static final int OP = 3;
    /** The item may not go into a Shulker Box (vanilla {@code canFitInsideContainerItems}). */
    public static final int NOT_ALLOWED = 4;
    /** The operation would move nothing (a no-op is refused, so every OK changed the state). */
    public static final int NOTHING = 5;
    public static final int FULL = 6;
    public static final int REQUEST_ID = 7;
    /** The source is not an accessible box (not a box, a stack of several, or an unresolved loot table). */
    public static final int SOURCE = 8;
    /** The open menu is not a supported parent. */
    public static final int PARENT = 9;

    private ShulkerDetail() {
    }
}
