package unified.qol.core.item;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * The quick-access selection shared by two features through the Core (shulker-access-v1.md §10.2, Q-SA12): Shulker
 * Access sets which inner slot of which hovered box is selected; Shulker Preview draws it inside its own full grid, so
 * the two never overlap. Client thread only; the stack is compared by identity, so another box never shows it.
 */
public final class ShulkerSelection {
    /** The compact selection shown when the full preview is unavailable. */
    public record Indicator(ItemStack box, int index, ItemStack item) implements TooltipComponent {}

    private static ItemStack stack;
    private static ItemContainerContents contents;
    private static boolean shown;
    private static int slot = -1;

    private ShulkerSelection() {
    }

    /** Selects inner slot {@code index} (0–26) of {@code box}; -1 clears it. */
    public static void select(ItemStack box, int index) {
        ItemContainerContents current = index < 0 ? null : box.get(DataComponents.CONTAINER);
        if (stack != box || slot != index || contents != current) shown = false;
        contents = current;
        stack = index < 0 ? null : box;
        slot = index;
    }

    public static void displayed(ItemStack box, int index) {
        if (index >= 0 && of(box) == index) shown = true;
    }

    public static boolean visible(ItemStack box, int index) {
        return shown && index >= 0 && of(box) == index;
    }

    public static void clear() {
        select(null, -1);
    }

    /** The selected inner slot of {@code box}, or -1 when {@code box} has no selection. */
    public static int of(ItemStack box) {
        return box != null && box == stack && contents == box.get(DataComponents.CONTAINER) ? slot : -1;
    }
}
