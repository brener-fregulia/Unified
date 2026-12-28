package unified.qol.core.era;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/**
 * Whether an item's tooltip shows one of its components. In 1.21.4 there is no list of hidden components: the whole
 * tooltip, the item's own lines (contents among them) and each enchantment list have a mark of their own.
 */
public final class EraShown {
    private EraShown() {
    }

    public static boolean shows(ItemStack stack, DataComponentType<?> type) {
        if (stack.has(DataComponents.HIDE_TOOLTIP)) {
            return false;
        }
        if (type == DataComponents.CONTAINER || type == DataComponents.BUNDLE_CONTENTS) {
            return !stack.has(DataComponents.HIDE_ADDITIONAL_TOOLTIP);
        }
        return !(stack.get(type) instanceof ItemEnchantments enchantments)
                || enchantments.withTooltip(true).equals(enchantments);
    }
}
