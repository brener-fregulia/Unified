package unified.qol.core.era;

/** How a mount moves under the player who rides it. */
public final class EraRiding {
    /** What it keeps of its velocity before each tick's movement. Until 1.21.4 the client also slows the mount it rides as a mob it does not move itself: 2 % every tick. */
    public static final double KEPT = 0.98;

    private EraRiding() {
    }
}
