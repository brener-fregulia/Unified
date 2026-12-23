package unified.server.common.era;

/** Before 26.3 every brew takes 400 ticks and a stand does not save that (MV2.3 adapter). */
public final class Brewing {
    /** The brew's total ticks when the stand's data does not say. */
    public static final int UNSAVED_TOTAL = 400;

    private Brewing() {}
}
