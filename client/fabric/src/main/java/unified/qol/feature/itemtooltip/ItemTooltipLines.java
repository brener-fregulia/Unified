package unified.qol.feature.itemtooltip;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.enchantment.Enchantment;
import unified.qol.core.SettingsSnapshot;
import unified.qol.core.item.ItemDurability;
import unified.qol.core.text.RomanNumerals;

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

    /**
     * Mixin entry point for each enchantment line of an item's or book's tooltip ({@code ItemEnchantments.addToTooltip},
     * which calls {@code Enchantment.getFullname}): {@code vanilla} unchanged unless "Show maximum enchantment levels" is
     * on; then the same name and colour (gray, red for curses) followed by the level and the enchantment's registered
     * maximum, {@code Unbreaking III/III}, single-level ones included ({@code Mending I/I}).
     */
    public static Component enchantment(Holder<Enchantment> enchantment, int level, Component vanilla) {
        return enchantment(enchantment, level, vanilla, EnhancedItemTooltipFeature.activeSettings());
    }

    /** As {@link #enchantment(Holder, int, Component)} with the given settings ({@code null}: vanilla). */
    static Component enchantment(Holder<Enchantment> enchantment, int level, Component vanilla,
            SettingsSnapshot settings) {
        if (settings == null || !settings.getBoolean(EnhancedItemTooltipSettings.SHOW_MAX_ENCHANTMENT_LEVELS)) {
            return vanilla;
        }
        // Built as Enchantment.getFullname builds its line, from the definition, never from translated text.
        MutableComponent line = enchantment.value().description().copy();
        line = ComponentUtils.mergeStyles(line, Style.EMPTY.withColor(enchantment.is(EnchantmentTags.CURSE)
                ? ChatFormatting.RED : ChatFormatting.GRAY));
        line.append(CommonComponents.SPACE).append(Component.literal(levelText(level,
                enchantment.value().getMaxLevel(), settings.getBoolean(EnhancedItemTooltipSettings.USE_ROMAN_NUMERALS))));
        return line;
    }

    /**
     * {@code level/max}, both in Roman or Arabic numerals; values outside Roman numerals' 1–3999 stay Arabic. A level
     * above the maximum is shown as it is, never clamped.
     */
    static String levelText(int level, int max, boolean roman) {
        return RomanNumerals.format(level, roman) + "/" + RomanNumerals.format(max, roman);
    }
}
