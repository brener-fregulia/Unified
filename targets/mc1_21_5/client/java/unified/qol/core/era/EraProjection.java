package unified.qol.core.era;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import unified.qol.mixin.GameRendererFovAccessor;

/** Where a point of the world is on the screen (1.21.5: from the camera and the field of view of the frame). */
public final class EraProjection {
    private EraProjection() {
    }

    /** Normalized: x and y from -1 to 1, y up. */
    public static Vec3 toScreen(Minecraft mc, Vec3 point) {
        var camera = mc.gameRenderer.getMainCamera();
        float fov = (float) ((GameRendererFovAccessor) mc.gameRenderer).qolUnified$fov(camera, 0, true);
        var matrix = mc.gameRenderer.getProjectionMatrix(fov).rotate(camera.rotation().conjugate(new Quaternionf()));
        return new Vec3(matrix.transformProject(point.subtract(camera.getPosition()).toVector3f()));
    }

    public static Vec3 position(Camera camera) {
        return camera.getPosition();
    }
}
