package unified.qol.core.item;

import net.minecraft.world.item.ItemStack;

/**
 * The quick-access selection shared by two features through the Core (shulker-access-v1.md §10.2, Q-SA12): Shulker
 * Access sets which inner slot of which hovered box is selected; Shulker Preview draws it inside its own full grid, so
 * the two never overlap. Client thread only; the stack is compared by identity, so another box never shows it.
 */
public final class ShulkerSelection {
    private static ItemStack stack;
    private static int slot = -1;

    private ShulkerSelection() {
    }

    /** Selects inner slot {@code index} (0–26) of {@code box}; -1 clears it. */
    public static void select(ItemStack box, int index) {
        stack = index < 0 ? null : box;
        slot = index;
    }

    public static void clear() {
        select(null, -1);
    }

    /** The selected inner slot of {@code box}, or -1 when {@code box} has no selection. */
    public static int of(ItemStack box) {
        return box != null && box == stack ? slot : -1;
    }
}
