package unified.qol.core.era;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;

/** 1.21.10 has no gizmos: the rectangles of a frame are drawn with vanilla's debug renderer (WorldQuadsMixin). */
public final class EraWorldQuads {
    private static WorldQuads shown;

    private EraWorldQuads() {
    }

    /** For the frame being collected; drawn once. */
    public static void show(WorldQuads quads) {
        shown = quads;
    }

    /** From the end of the debug renderer's opaque pass; the camera is the origin of {@code poses}. */
    public static void draw(PoseStack poses, MultiBufferSource buffers, double cameraX, double cameraY, double cameraZ) {
        WorldQuads quads = shown;
        if (quads == null) {
            return;
        }
        shown = null;
        VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());
        PoseStack.Pose pose = poses.last();
        Vec3 camera = new Vec3(cameraX, cameraY, cameraZ);
        quads.emit((a, b, c, d, argb) -> {
            corner(out, pose, a.subtract(camera), argb);
            corner(out, pose, b.subtract(camera), argb);
            corner(out, pose, c.subtract(camera), argb);
            corner(out, pose, d.subtract(camera), argb);
        });
    }

    private static void corner(VertexConsumer out, PoseStack.Pose pose, Vec3 at, int argb) {
        out.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(argb);
    }
}
