package unified.qol.core.era;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

/** What a stack says of itself (1.21.1). */
public final class EraStacks {
    private EraStacks() {
    }

    /** The item's own name, whatever a player called the stack. */
    public static Component itemName(ItemStack stack) {
        Component given = stack.get(DataComponents.ITEM_NAME);
        return given != null ? given : stack.getItem().getName(stack);
    }

    /** The first line of the stack's tooltip, as vanilla writes it there. */
    public static Component styledName(ItemStack stack) {
        MutableComponent name = Component.empty().append(stack.getHoverName()).withStyle(stack.getRarity().color());
        return stack.has(DataComponents.CUSTOM_NAME) ? name.withStyle(ChatFormatting.ITALIC) : name;
    }

    /** Whether using the stack eats it: food says so itself here, and a drink has its own use animation. */
    public static boolean consumable(ItemStack stack) {
        return stack.has(DataComponents.FOOD);
    }
}
