package unified.server.paper;

/**
 * Minecraft's {@code Player.isWithinBlockInteractionRange(pos, buffer)} for Paper, from public values: the squared
 * distance from the eye to the block's unit box is below {@code (range + REACH_BUFFER)²}. Same buffer as Unified
 * Server Fabric, so both platforms accept the same targets.
 */
final class Reach {
    /** Extra reach beyond the player's block interaction range, for movement between targeting and handling. */
    static final double REACH_BUFFER = 1.0;

    private Reach() {
    }

    static boolean withinBlock(double eyeX, double eyeY, double eyeZ, int x, int y, int z, double range) {
        double dx = axis(eyeX, x);
        double dy = axis(eyeY, y);
        double dz = axis(eyeZ, z);
        double max = range + REACH_BUFFER;
        return dx * dx + dy * dy + dz * dz < max * max;
    }

    /**
     * Minecraft's {@code Player.isWithinEntityInteractionRange(entity, buffer)}: the squared distance from the eye to
     * the entity's bounding box is below {@code (range + REACH_BUFFER)²}.
     */
    static boolean withinBox(double eyeX, double eyeY, double eyeZ, double minX, double minY, double minZ,
            double maxX, double maxY, double maxZ, double range) {
        double dx = Math.max(0, Math.max(minX - eyeX, eyeX - maxX));
        double dy = Math.max(0, Math.max(minY - eyeY, eyeY - maxY));
        double dz = Math.max(0, Math.max(minZ - eyeZ, eyeZ - maxZ));
        double max = range + REACH_BUFFER;
        return dx * dx + dy * dy + dz * dz < max * max;
    }

    /** Distance from {@code eye} to the interval [{@code min}, {@code min + 1}] on one axis. */
    private static double axis(double eye, int min) {
        return Math.max(0, Math.max(min - eye, eye - (min + 1.0)));
    }
}
