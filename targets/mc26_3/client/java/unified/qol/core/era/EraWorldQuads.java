package unified.qol.core.era;

import net.minecraft.gizmos.Gizmos;

/** Since 1.21.11: vanilla's gizmos, for the frame being collected. */
public final class EraWorldQuads {
    private EraWorldQuads() {
    }

    public static void show(WorldQuads quads) {
        Gizmos.addGizmo((out, alpha) -> quads.emit(out::addQuad));
    }
}
