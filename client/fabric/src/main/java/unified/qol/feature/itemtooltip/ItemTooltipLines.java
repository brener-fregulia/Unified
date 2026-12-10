package unified.qol.feature.itemtooltip;

import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import unified.qol.core.SettingsSnapshot;
import unified.qol.core.item.ItemDurability;

/** The lines Enhanced Item Tooltip adds or changes (enhanced-item-tooltip-v1.md §3–§4). */
public final class ItemTooltipLines {
    /** Vanilla's own durability line ("Durability: %s / %s", "Durabilidade: %s / %s"). */
    static final String DURABILITY_KEY = "item.durability";

    private ItemTooltipLines() {
    }

    /**
     * Mixin entry point, at the place vanilla's advanced (F3+H) details start: adds the durability line of a damageable
     * stack unless vanilla is about to add the same line itself.
     */
    public static void durability(ItemStack stack, TooltipDisplay display, TooltipFlag flag,
            Consumer<Component> builder) {
        SettingsSnapshot settings = EnhancedItemTooltipFeature.activeSettings();
        if (showDurability(settings != null && settings.getBoolean(EnhancedItemTooltipSettings.SHOW_DURABILITY),
                ItemDurability.applies(stack), display.shows(DataComponents.DAMAGE), flag.isAdvanced(),
                stack.isDamaged())) {
            builder.accept(Component.translatable(DURABILITY_KEY, ItemDurability.remaining(stack),
                    ItemDurability.max(stack)));
        }
    }

    /**
     * Whether to add the line: the setting is on, the stack has a durability, the tooltip shows its damage, and vanilla
     * does not show it already (vanilla adds it only in advanced tooltips and only for damaged stacks).
     */
    static boolean showDurability(boolean enabled, boolean damageable, boolean damageShown, boolean advanced,
            boolean damaged) {
        return enabled && damageable && damageShown && !(advanced && damaged);
    }
}
