package unified.qol.core.gui;

import java.util.List;
import org.jspecify.annotations.Nullable;

/** Every contribution's allocation, in order then id. */
public record GuiLayout(List<GuiAllocation> allocations) {
    public GuiLayout {
        allocations = List.copyOf(allocations);
    }

    /** The allocation of {@code id}, or null when there is none. */
    public @Nullable GuiAllocation of(String id) {
        for (GuiAllocation allocation : allocations) {
            if (allocation.id().equals(id)) {
                return allocation;
            }
        }
        return null;
    }
}
