package unified.qol.core.era;

import net.minecraft.world.phys.Vec3;

/** Flat colored rectangles in the world, handed to the running version's debug drawing by {@code EraWorldQuads}. */
public interface WorldQuads {
    void emit(Sink out);

    /** One rectangle: its corners in order and its ARGB color. */
    interface Sink {
        void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int argb);
    }
}
