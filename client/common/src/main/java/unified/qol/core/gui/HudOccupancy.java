package unified.qol.core.gui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Screen areas HUD elements of different features drew in the latest frame, so one can keep clear of another without
 * reaching into its implementation (enhanced-debug-v1.md §7.4: the entity-count label avoids Target Info's panel).
 * An element publishes its rectangle on every frame it draws and releases it when it does not; a rectangle not
 * republished for {@link #STALE_NANOS} is ignored. Render thread only.
 */
public final class HudOccupancy {
    static final long STALE_NANOS = 250_000_000L;
    private static final Map<String, GuiRect> AREAS = new HashMap<>();
    private static final Map<String, Long> STAMPS = new HashMap<>();

    private HudOccupancy() {
    }

    public static void occupy(String owner, GuiRect area) {
        AREAS.put(owner, area);
        STAMPS.put(owner, System.nanoTime());
    }

    public static void release(String owner) {
        if (AREAS.remove(owner) != null) {
            STAMPS.remove(owner);
        }
    }

    /** The current areas of every other owner. */
    public static List<GuiRect> others(String owner) {
        return others(owner, System.nanoTime());
    }

    static List<GuiRect> others(String owner, long now) {
        if (AREAS.isEmpty()) {
            return List.of();
        }
        var out = new ArrayList<GuiRect>();
        AREAS.forEach((id, area) -> {
            if (!id.equals(owner) && now - STAMPS.get(id) <= STALE_NANOS) {
                out.add(area);
            }
        });
        return out;
    }

    /**
     * Where a {@code box} should go to stay clear of {@code areas}: unchanged when it overlaps none, otherwise moved
     * straight down below each area it overlaps, in order of their tops.
     */
    public static GuiRect below(GuiRect box, List<GuiRect> areas, int gap) {
        if (areas.isEmpty()) {
            return box;
        }
        var sorted = new ArrayList<>(areas);
        sorted.sort((a, b) -> Integer.compare(a.y(), b.y()));
        GuiRect moved = box;
        for (GuiRect area : sorted) {
            if (moved.intersects(area)) {
                moved = new GuiRect(moved.x(), area.bottom() + gap, moved.width(), moved.height());
            }
        }
        return moved;
    }

    static void clearForTests() {
        AREAS.clear();
        STAMPS.clear();
    }
}
