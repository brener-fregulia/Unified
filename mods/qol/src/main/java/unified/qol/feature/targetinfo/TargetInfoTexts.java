package unified.qol.feature.targetinfo;

/** Translation keys of the Target Info overlay. Every constant must exist in en_us and pt_br. */
public final class TargetInfoTexts {
    private static final String P = "qol_unified.target_info.";

    public static final String HONEY = P + "honey";
    public static final String POWER = P + "power";
    public static final String LEVER = P + "lever";
    public static final String BUTTON = P + "button";
    public static final String LAMP = P + "lamp";
    public static final String ON = P + "on";
    public static final String OFF = P + "off";
    public static final String PRESSED = P + "pressed";
    public static final String RELEASED = P + "released";
    public static final String DELAY = P + "delay";
    public static final String POWERED = P + "powered";
    public static final String UNPOWERED = P + "unpowered";
    public static final String LOCKED = P + "locked";
    public static final String MODE = P + "mode";
    public static final String MODE_COMPARE = P + "mode.compare";
    public static final String MODE_SUBTRACT = P + "mode.subtract";
    public static final String GROWTH = P + "growth";
    public static final String MATURE = P + "mature";
    public static final String OWNER = P + "owner";
    /** Tame, but the server did not send the owner (horse family) or none is set (§19). */
    public static final String TAMED = P + "tamed";
    /** Tame, owner UUID known, but no local source knows the name (§19). Never names anyone. */
    public static final String TAMED_OWNER_UNAVAILABLE = P + "tamed_owner_unavailable";
    public static final String HEALTH = P + "health";
    public static final String REQUIRES = P + "requires";
    public static final String COUNT = P + "count";
    /** A placed shulker box's icon shows its contents as last seen, not live (§17). */
    public static final String SHULKER_LAST_SEEN = P + "shulker_last_seen";

    private TargetInfoTexts() {
    }
}
