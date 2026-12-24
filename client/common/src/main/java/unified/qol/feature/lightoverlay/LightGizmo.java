package unified.qol.feature.lightoverlay;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.gizmos.Gizmo;
import net.minecraft.gizmos.GizmoPrimitives;
import net.minecraft.world.phys.Vec3;

/**
 * An immutable picture of every visible number: flat rectangles just above each surface, drawn by vanilla's gizmo
 * renderer with its normal depth test, so blocks in front hide them. Built when something changes, not per frame.
 */
final class LightGizmo implements Gizmo {
    // Vanilla draws opaque gizmos before the others and lets neither hide the other by depth, so the plate is opaque
    // and the ink just short of it: the ink always ends up on top.
    static final int BLOCK_COLOR = 0xFEFFE08A;
    static final int SKY_COLOR = 0xFE8AD0FF;
    static final int HINT_COLOR = 0xFEE05CFF;
    private static final int PLATE_COLOR = 0xFF1C1C1C;
    private static final double PLATE_LIFT = 0.012;
    private static final double INK_LIFT = 0.022;

    private final Vec3[] corners;
    private final int[] colors;
    private final int labels;

    private LightGizmo(List<Vec3> corners, List<Integer> colors, int labels) {
        this.corners = corners.toArray(Vec3[]::new);
        this.colors = colors.stream().mapToInt(Integer::intValue).toArray();
        this.labels = labels;
    }

    int labels() {
        return labels;
    }

    @Override
    public void emit(GizmoPrimitives out, float alpha) {
        for (int i = 0; i < colors.length; i++) {
            out.addQuad(corners[4 * i], corners[4 * i + 1], corners[4 * i + 2], corners[4 * i + 3], colors[i]);
        }
    }

    /** Collects numbers; {@code quadrant} (0 south, 1 west, 2 north, 3 east) is the direction their tops point to. */
    static final class Builder {
        private final List<Vec3> corners = new ArrayList<>();
        private final List<Integer> colors = new ArrayList<>();
        private final int upX;
        private final int upZ;
        private final boolean block;
        private final boolean sky;
        private int labels;

        Builder(int quadrant, boolean block, boolean sky) {
            upX = quadrant == 1 ? -1 : quadrant == 3 ? 1 : 0;
            upZ = quadrant == 0 ? 1 : quadrant == 2 ? -1 : 0;
            this.block = block;
            this.sky = sky;
        }

        void add(int x, int y, int z, int label, boolean hint) {
            labels++;
            double surface = y - 1 + LightLabel.height(label) / 16.0;
            Plane plane = new Plane(x + 0.5, surface, z + 0.5);
            if (block && sky) {
                number(plane, LightLabel.block(label), -0.2, 0.36, BLOCK_COLOR);
                number(plane, LightLabel.sky(label), 0.2, 0.36, SKY_COLOR);
            } else {
                number(plane, block ? LightLabel.block(label) : LightLabel.sky(label), 0, 0.5,
                        block ? BLOCK_COLOR : SKY_COLOR);
            }
            if (hint && LightLabel.hint(label)) {
                frame(plane);
            }
        }

        private void number(Plane plane, int value, double centerU, double height, int color) {
            double width = LightDigits.width(value) * height;
            double u = centerU - width / 2;
            double v = -height / 2;
            double pad = 0.04;
            quad(plane, u - pad, v - pad, u + width + pad, v + height + pad, PLATE_LIFT, PLATE_COLOR);
            LightDigits.emit(value, (u0, v0, u1, v1) -> quad(plane, u + u0 * height, v + v0 * height, u + u1 * height,
                    v + v1 * height, INK_LIFT, color));
        }

        /** The spawn-surface hint is a frame around the space, never a color of the number. */
        private void frame(Plane plane) {
            double out = 0.46;
            double in = 0.42;
            quad(plane, -out, in, out, out, INK_LIFT, HINT_COLOR);
            quad(plane, -out, -out, out, -in, INK_LIFT, HINT_COLOR);
            quad(plane, -out, -in, -in, in, INK_LIFT, HINT_COLOR);
            quad(plane, in, -in, out, in, INK_LIFT, HINT_COLOR);
        }

        private void quad(Plane plane, double u0, double v0, double u1, double v1, double lift, int color) {
            corners.add(point(plane, u0, v0, lift));
            corners.add(point(plane, u1, v0, lift));
            corners.add(point(plane, u1, v1, lift));
            corners.add(point(plane, u0, v1, lift));
            colors.add(color);
        }

        /** Right is up turned clockwise seen from above: up = south (+Z) gives right = west (-X). */
        private Vec3 point(Plane plane, double u, double v, double lift) {
            return new Vec3(plane.x + v * upX - u * upZ, plane.y + lift, plane.z + v * upZ + u * upX);
        }

        LightGizmo build() {
            return new LightGizmo(corners, colors, labels);
        }
    }

    private record Plane(double x, double y, double z) {
    }
}
