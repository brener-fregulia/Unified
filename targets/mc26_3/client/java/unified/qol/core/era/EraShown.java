package unified.qol.core.era;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.TooltipDisplay;

/** Whether an item's tooltip shows one of its components (version adapter). */
public final class EraShown {
    private EraShown() {
    }

    public static boolean shows(ItemStack stack, DataComponentType<?> type) {
        return stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT).shows(type);
    }
}
