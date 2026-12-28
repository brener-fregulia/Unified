package unified.qol.core.era;

import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.resources.Identifier;

/** What an entry adds to the F3 screen (version adapter). */
public final class EraDebug {
    private EraDebug() {
    }

    /** An ordinary F3 line. */
    public static void debugLine(DebugScreenDisplayer displayer, String line) {
        displayer.addLine(line);
    }

    /**
     * A titled block of F3 lines (Enhanced Debug metrics). 26.3 groups have no title or accent: the lines are grouped
     * under the identifier and the first line names the metric's subject.
     */
    public static void debugGroup(DebugScreenDisplayer displayer, Identifier id, String title, int rgb,
            java.util.List<String> lines) {
        displayer.addToGroup(id, lines);
    }
}
