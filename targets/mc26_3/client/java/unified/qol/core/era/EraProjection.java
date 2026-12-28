package unified.qol.core.era;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** Where a point of the world is on the screen (version adapter). */
public final class EraProjection {
    private EraProjection() {
    }

    /** Normalized: x and y from -1 to 1, y up. */
    public static Vec3 toScreen(Minecraft mc, Vec3 point) {
        return mc.gameRenderer.projectPointToScreen(point);
    }

    public static Vec3 position(Camera camera) {
        return camera.position();
    }
}
