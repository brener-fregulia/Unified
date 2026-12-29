package unified.qol.core.era;

/** How a mount moves under the player who rides it. */
public final class EraRiding {
    /** What it keeps of its velocity before each tick's movement. Since 1.21.5 the client moves the mount it rides as the server moves other mobs. */
    public static final double KEPT = 1.0;

    private EraRiding() {
    }
}
