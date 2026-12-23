package unified.qol.core.gui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * MG1 of the modular inventory GUI (modular-inventory-gui-v1.md §2–§5): pure, Minecraft-free geometry for Unified
 * contributions stacked in the band above a container screen's image. The coordinator owns geometry only; each feature
 * draws, handles input and focuses its own widgets inside the rectangle it receives. The vanilla container is never
 * moved: the band is the space between the screen top and {@code containerTop}. All values are GUI-scaled pixels.
 */
public final class InventoryLayoutCoordinator {
    /** Between rows, and between the lowest row and the container. */
    public static final int GAP = 2;

    private static final Comparator<GuiContribution> DRAW_ORDER =
            Comparator.comparingInt(GuiContribution::order).thenComparing(GuiContribution::id);
    /** Who gives up space first: lowest priority, then the one drawn lowest (largest order), then id. */
    private static final Comparator<GuiContribution> GIVES_UP_FIRST = Comparator.comparingInt(GuiContribution::priority)
            .thenComparingInt(c -> -c.order()).thenComparing(GuiContribution::id);

    private InventoryLayoutCoordinator() {
    }

    /**
     * Deterministic: the same input and contributions (in any list order) give the same layout. Steps (spec §5):
     * every remaining row full; else every remaining row compact; else the lowest-priority row collapses and the steps
     * repeat. A row whose free width (after obstacles) is under its minimum width also collapses.
     *
     * @throws IllegalArgumentException when two contributions share an id
     */
    public static GuiLayout layout(GuiLayoutInput input, List<GuiContribution> contributions) {
        Set<String> ids = new HashSet<>();
        for (GuiContribution c : contributions) {
            if (!ids.add(c.id())) {
                throw new IllegalArgumentException("duplicate contribution id in "
                        + contributions.stream().map(GuiContribution::id).toList());
            }
        }
        List<GuiContribution> sorted = new ArrayList<>(contributions);
        sorted.sort(DRAW_ORDER);
        Map<String, GuiAllocation> result = new LinkedHashMap<>();
        List<GuiContribution> remaining = new ArrayList<>();
        for (GuiContribution c : sorted) {
            if (c.visible()) {
                remaining.add(c);
            } else {
                result.put(c.id(), new GuiAllocation(c.id(), GuiSlotState.HIDDEN, null));
            }
        }
        int left = Math.max(0, input.containerLeft());
        int right = Math.min(input.screenWidth(), input.containerLeft() + input.containerWidth());
        // The band ends GAP above the container and never above the screen top.
        int bottom = Math.min(input.containerTop(), input.screenHeight()) - GAP;
        while (!remaining.isEmpty()) {
            Attempt attempt = place(remaining, false, left, right, bottom, input.obstacles());
            if (attempt == null) {
                attempt = place(remaining, true, left, right, bottom, input.obstacles());
            }
            if (attempt instanceof Placed(List<GuiAllocation> rows)) {
                for (GuiAllocation row : rows) {
                    result.put(row.id(), row);
                }
                break;
            }
            GuiContribution drop = attempt instanceof TooNarrow(GuiContribution who) ? who : first(remaining);
            remaining.remove(drop);
            result.put(drop.id(), new GuiAllocation(drop.id(), GuiSlotState.COLLAPSED, null));
        }
        List<GuiAllocation> allocations = new ArrayList<>(sorted.size());
        for (GuiContribution c : sorted) {
            allocations.add(result.get(c.id()));
        }
        return new GuiLayout(allocations);
    }

    /** The contribution that gives up space first (Kotlin's minWith: the first minimum; ids are unique). */
    private static GuiContribution first(List<GuiContribution> remaining) {
        GuiContribution min = remaining.getFirst();
        for (GuiContribution c : remaining) {
            if (GIVES_UP_FIRST.compare(c, min) < 0) {
                min = c;
            }
        }
        return min;
    }

    private sealed interface Attempt permits Placed, TooNarrow {
    }

    private record Placed(List<GuiAllocation> rows) implements Attempt {
    }

    private record TooNarrow(GuiContribution who) implements Attempt {
    }

    /** Null when the rows do not fit vertically at this size. */
    private static @Nullable Attempt place(List<GuiContribution> rows, boolean compact, int left, int right,
            int bottom, List<GuiRect> obstacles) {
        int y = bottom;
        List<GuiAllocation> placed = new ArrayList<>(rows.size());
        // Stack upward from the container: the largest order sits directly above it.
        for (int i = rows.size() - 1; i >= 0; i--) {
            GuiContribution c = rows.get(i);
            int h = compact ? c.compactHeight() : c.preferredHeight();
            y -= h;
            if (y < 0) {
                return null;
            }
            int start = left + c.inset();
            int end = right - c.inset();
            for (GuiRect o : obstacles) {
                if (o.isEmpty() || o.y() >= y + h || o.bottom() <= y || o.right() <= start || o.x() >= end) {
                    continue;
                }
                // Shorten the row from the side the obstacle is on.
                if (o.x() + o.width() / 2 < (start + end) / 2) {
                    start = Math.max(start, o.right() + GAP);
                } else {
                    end = Math.min(end, o.x() - GAP);
                }
            }
            int free = end - start;
            if (free < c.minWidth()) {
                return new TooNarrow(c);
            }
            int w = Math.min(c.preferredWidth(), free);
            int x = c.align() == GuiAlign.START ? start : end - w;
            placed.add(new GuiAllocation(c.id(), compact ? GuiSlotState.COMPACT : GuiSlotState.FULL,
                    new GuiRect(x, y, w, h)));
            y -= GAP;
        }
        return new Placed(placed);
    }
}
