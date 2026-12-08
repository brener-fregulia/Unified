package unified.qol.core.gui;

import org.jspecify.annotations.Nullable;

/** One contribution's result: its state and, when placed, its rectangle. */
public record GuiAllocation(String id, GuiSlotState state, @Nullable GuiRect rect) {
    public boolean placed() {
        return rect != null;
    }
}
