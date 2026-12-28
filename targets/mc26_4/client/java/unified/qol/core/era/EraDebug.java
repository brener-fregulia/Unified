package unified.qol.core.era;

import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.resources.Identifier;

/** What an entry adds to the F3 screen (version adapter). */
public final class EraDebug {
    private EraDebug() {
    }

    /** An ordinary F3 line: 26.4 keeps only priority lines and groups. */
    public static void debugLine(DebugScreenDisplayer displayer, String line) {
        displayer.addPriorityLine(line);
    }

    private static final java.util.Map<Identifier, Object[]> DEBUG_GROUPS = new java.util.HashMap<>();

    /**
     * A titled block of F3 lines (Enhanced Debug metrics): a 26.4 debug group with the title and an accent bar in the
     * metric's color. Rebuilt only when the title (language) or the color changes; render thread.
     */
    public static void debugGroup(DebugScreenDisplayer displayer, Identifier id, String title, int rgb,
            java.util.List<String> lines) {
        Object[] cached = DEBUG_GROUPS.get(id);
        if (cached == null || !title.equals(cached[0]) || rgb != (int) cached[1]) {
            cached = new Object[] {title, rgb, net.minecraft.client.gui.components.debug.DebugGroup.Builder
                    .titled(title).withAccentColor(rgb).build()};
            DEBUG_GROUPS.put(id, cached);
        }
        displayer.addToGroup((net.minecraft.client.gui.components.debug.DebugGroup) cached[2], lines);
    }
}
