package unified.qol.feature.shulkeraccess;

/** Translation keys of Shulker Access. Every constant must exist in en_us and pt_br. */
public final class ShulkerAccessTexts {
    private static final String P = "qol_unified.shulker_access.";

    /** Action bar: no result within 5 s; nothing is retried and the server's state is shown. */
    public static final String UNKNOWN = P + "unknown";
    /** Action bar: a write could not be proven; Shulker Access stopped for this session. */
    public static final String FAULT = P + "fault";
    /** Action bar: the item may not go into a Shulker Box. */
    public static final String NOT_ALLOWED = P + "not_allowed";

    public static final String OBSERVE = P + "observe";
    /** Action bar (SA3.4): a Mouse Tweaks gesture over a shown box stopped at a step the server refused. */
    public static final String GESTURE_REFUSED = P + "gesture_refused";
    /** Action bar (SA3.4): a Mouse Tweaks gesture over a shown box stopped because the box or the menu changed. */
    public static final String GESTURE_INTERRUPTED = P + "gesture_interrupted";
    public static final String READ_ONLY = P + "read_only";

    private ShulkerAccessTexts() {
    }
}
