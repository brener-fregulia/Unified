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
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.enchantment.Enchantment;
import org.jspecify.annotations.Nullable;
import unified.qol.core.SettingsSnapshot;
import unified.qol.core.item.ItemDurability;
import unified.qol.core.text.RomanNumerals;

/** The lines Enhanced Item Tooltip adds or changes (enhanced-item-tooltip-v1.md §3–§4). */
public final class ItemTooltipLines {
    /** Vanilla's own durability line ("Durability: %s / %s", "Durabilidade: %s / %s"). */
    static final String DURABILITY_KEY = "item.durability";
    /** "%1$s: %2$s %3$s = %4$s": attribute name, base, signed bonus, total (FR1.1). */
    static final String ATTACK_DAMAGE_KEY = "qol_unified.feature.enhanced_item_tooltip.attack_damage";
    /** The enchantment bonus's colour: vanilla's own for a positive attribute bonus ("+2 Attack Damage"). */
    static final ChatFormatting BONUS_COLOR = ChatFormatting.BLUE;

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
     * which calls {@code Enchantment.getFullname}) and for the enchanting table's offer clue (ET1.1): {@code vanilla} unchanged unless "Show maximum enchantment levels" is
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

    /**
     * Mixin entry point for each attribute modifier of an item's tooltip ({@code ItemStack.addAttributeTooltips}): the
     * {@code display} vanilla would use, unless this is the weapon's base attack damage line ("8 Attack Damage", only
     * shown with a player) and its enchantments add an unconditional bonus; then vanilla's own override display with
     * the same line enhanced, "Attack Damage: 8 + 2.5 = 10.5", in its place. Never adds a line.
     */
    public static ItemAttributeModifiers.Display attributeDisplay(ItemStack stack, @Nullable Player player,
            Holder<Attribute> attribute, AttributeModifier modifier, ItemAttributeModifiers.Display display) {
        return attributeDisplay(stack, player, attribute, modifier, display,
                EnhancedItemTooltipFeature.activeSettings());
    }

    /** As {@link #attributeDisplay(ItemStack, Player, Holder, AttributeModifier, ItemAttributeModifiers.Display)}. */
    @SuppressWarnings("deprecation") // Holder.is(Holder), as vanilla compares attributes
    static ItemAttributeModifiers.Display attributeDisplay(ItemStack stack, @Nullable Player player,
            Holder<Attribute> attribute, AttributeModifier modifier, ItemAttributeModifiers.Display display,
            @Nullable SettingsSnapshot settings) {
        if (settings == null || !settings.getBoolean(EnhancedItemTooltipSettings.SHOW_ENCHANTMENT_DAMAGE_BONUS)
                || player == null || display != ItemAttributeModifiers.Display.attributeModifiers()
                || !modifier.is(Item.BASE_ATTACK_DAMAGE_ID) || !attribute.is(Attributes.ATTACK_DAMAGE)
                || modifier.operation() != AttributeModifier.Operation.ADD_VALUE) {
            return display;
        }
        // As vanilla's line: the item's base modifier plus the player's base attack damage.
        Component line = attackDamageLine(stack, attribute,
                modifier.amount() + player.getAttributeBaseValue(Attributes.ATTACK_DAMAGE));
        return line == null ? display : ItemAttributeModifiers.Display.override(line);
    }

    /**
     * For a loader that writes the base attack damage line itself and ignores displays: the enhanced line for the shown
     * {@code value} without its leading space, or {@code null} to keep the loader's line.
     */
    public static @Nullable Component loaderAttackDamage(ItemStack stack, @Nullable Player player, double value) {
        SettingsSnapshot settings = EnhancedItemTooltipFeature.activeSettings();
        if (settings == null || !settings.getBoolean(EnhancedItemTooltipSettings.SHOW_ENCHANTMENT_DAMAGE_BONUS)
                || player == null) {
            return null;
        }
        Component line = attackDamageLine(stack, Attributes.ATTACK_DAMAGE, value);
        return line == null ? null : line.getSiblings().getFirst();
    }

    /**
     * The enhanced line for {@code base} damage, or {@code null} (vanilla's line stays) when the enchantments add
     * nothing that applies to every target or cannot be evaluated.
     */
    static @Nullable Component attackDamageLine(ItemStack stack, Holder<Attribute> attribute, double base) {
        var steps = EnchantmentDamage.steps(stack);
        if (steps.isEmpty() || steps.get().isEmpty()) {
            return null;
        }
        float start = (float) base;
        float total = AttackDamageBonus.apply(start, steps.get());
        String[] parts = AttackDamageBonus.parts(start, total, ItemAttributeModifiers.ATTRIBUTE_MODIFIER_FORMAT);
        if (parts == null) {
            return null;
        }
        return CommonComponents.space().append(Component.translatable(ATTACK_DAMAGE_KEY,
                Component.translatable(attribute.value().getDescriptionId()), parts[0],
                Component.literal(parts[1]).withStyle(BONUS_COLOR), parts[2])).withStyle(ChatFormatting.DARK_GREEN);
    }
}
