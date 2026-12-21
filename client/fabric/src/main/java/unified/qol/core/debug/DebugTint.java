package unified.qol.core.debug;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;

/**
 * Per-frame colors of F3 text by object identity (enhanced-debug-v1.md §5.1). While the overlay asks each entry for
 * its lines, the lines (and 26.4 fact names and values) are tagged with that entry's color; when the overlay draws a
 * piece of text, it asks for the tag and falls back to vanilla's color. Only the default color changes: formatting
 * codes inside the text still win. Render thread only.
 */
public final class DebugTint {
    private static final int NONE = 0;
    private static final IdentityHashMap<Object, Integer> TAGS = new IdentityHashMap<>();
    /** Text drawn in the frame being built, while recording; null otherwise (the normal case). */
    private static List<Drawn> recording;
    private static List<Drawn> lastFrame = List.of();

    /** One piece of F3 text as drawn, with its final ARGB color (game tests, enhanced-debug-v1.md §9). */
    public record Drawn(String text, int argb) {
    }

    private DebugTint() {
    }

    /** The ARGB color of the entry whose lines are being added now; 0 between entries. */
    private static int current;

    /**
     * Runs one entry's {@code display} with its color: everything the entry adds through vanilla's own displayer
     * meanwhile is tagged (enhanced-debug-v1.md §4.1). Vanilla's displayer object itself is never replaced, so mods
     * that cast it to an interface they add to it (Sodium) keep working.
     */
    public static void during(int argb, Runnable display) {
        if (argb == NONE) {
            display.run();
            return;
        }
        int outer = current;
        current = argb;
        try {
            display.run();
        } finally {
            current = outer;
        }
    }

    /** Tags text vanilla's displayer received, with the color of the entry being displayed, if any. */
    public static void tagCurrent(Object text) {
        if (current != NONE) {
            tag(text, current);
        }
    }

    /** {@link #tagCurrent(Object)} for each line. */
    public static void tagCurrentAll(Iterable<?> lines) {
        if (current != NONE && lines != null) {
            for (Object line : lines) {
                tag(line, current);
            }
        }
    }

    /** Start of an F3 frame: forget the previous frame's tags. */
    public static void beginFrame() {
        if (recording != null) {
            lastFrame = List.copyOf(recording);
            recording.clear();
        }
        if (!TAGS.isEmpty()) {
            TAGS.clear();
        }
    }

    /** Tags one piece of text with an opaque ARGB color; 0 or empty text is ignored. */
    public static void tag(Object text, int argb) {
        if (text == null || argb == NONE || text instanceof String s && s.isEmpty()) {
            return;
        }
        Integer previous = TAGS.put(text, argb);
        if (previous != null && previous != argb) {
            TAGS.put(text, NONE); // the same object from two entries: keep vanilla's color
        }
    }

    /** The color to draw {@code text} with: its tag, or vanilla's {@code argb}. */
    public static int tint(Object text, int argb) {
        int color = argb;
        if (!TAGS.isEmpty()) {
            Integer tagged = TAGS.get(text);
            color = tagged == null || tagged == NONE ? argb : tagged;
        }
        if (recording != null) {
            recording.add(new Drawn(text instanceof net.minecraft.network.chat.Component c ? c.getString()
                    : String.valueOf(text), color));
        }
        return color;
    }

    /** Starts or stops recording the drawn text; off by default and outside tests. */
    public static void record(boolean on) {
        recording = on ? new ArrayList<>() : null;
        lastFrame = List.of();
    }

    /** The text of the last complete F3 frame, while recording. */
    public static List<Drawn> recorded() {
        return lastFrame;
    }
}
