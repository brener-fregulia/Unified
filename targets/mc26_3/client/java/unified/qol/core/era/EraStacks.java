package unified.qol.core.era;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** What a stack says of itself (version adapter). */
public final class EraStacks {
    private EraStacks() {
    }

    /** The item's own name, whatever a player called the stack. */
    public static Component itemName(ItemStack stack) {
        return stack.getItemName();
    }

    /** The first line of the stack's tooltip. */
    public static Component styledName(ItemStack stack) {
        return stack.getStyledHoverName();
    }

    /** Whether using the stack eats or drinks it. */
    public static boolean consumable(ItemStack stack) {
        return stack.has(DataComponents.CONSUMABLE);
    }
}
