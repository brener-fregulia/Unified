package unified.qol.feature.itemtooltip;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.ConditionalEffect;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.enchantment.effects.AddValue;
import net.minecraft.world.item.enchantment.effects.AllOf;
import net.minecraft.world.item.enchantment.effects.EnchantmentValueEffect;
import net.minecraft.world.item.enchantment.effects.MultiplyValue;
import net.minecraft.world.item.enchantment.effects.SetValue;
import unified.qol.core.era.EraEnchantments;

/**
 * Reads the {@code minecraft:damage} effects of a stack's enchantments from their registered definitions
 * (enhanced-item-tooltip-v1.md §10): the definitions the server sent, so datapack and modded enchantments count as the
 * game counts them. Read-only: nothing on the stack, player or world changes.
 *
 * <p>Only effects without requirements are used: they apply to every target. An effect with requirements (Smite's
 * undead, Bane of Arthropods' arthropods, Impaling's aquatic mobs, any datapack condition) depends on the target or
 * the moment and cannot be evaluated in a tooltip, so it is left out, never shown as if it always applied. An
 * unconditional effect of a kind that cannot be evaluated without a target or chance ({@code minecraft:remove_binomial}
 * or a modded kind) makes the whole result unknown: the tooltip then keeps vanilla's line.
 */
final class EnchantmentDamage {
    private EnchantmentDamage() {
    }

    /** The steps of every unconditional damage effect, in vanilla's order; empty when one cannot be evaluated. */
    static Optional<List<AttackDamageBonus.Step>> steps(ItemStack stack) {
        ItemEnchantments enchantments = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        List<AttackDamageBonus.Step> steps = new ArrayList<>();
        for (Object2IntMap.Entry<Holder<Enchantment>> entry : enchantments.entrySet()) {
            int level = entry.getIntValue();
            for (ConditionalEffect<EnchantmentValueEffect> effect : entry.getKey().value()
                    .getEffects(EnchantmentEffectComponents.DAMAGE)) {
                if (effect.requirements().isPresent()) {
                    continue; // Target- or situation-dependent: never presented as unconditional.
                }
                if (!add(steps, effect.effect(), level)) {
                    return Optional.empty();
                }
            }
        }
        return Optional.of(steps);
    }

    private static boolean add(List<AttackDamageBonus.Step> steps, EnchantmentValueEffect effect, int level) {
        switch (effect) {
            case AddValue add -> steps.add(new AttackDamageBonus.Step(AttackDamageBonus.Kind.ADD,
                    add.value().calculate(level)));
            case MultiplyValue multiply -> steps.add(new AttackDamageBonus.Step(AttackDamageBonus.Kind.MULTIPLY,
                    multiply.factor().calculate(level)));
            case SetValue set -> steps.add(new AttackDamageBonus.Step(AttackDamageBonus.Kind.SET,
                    set.value().calculate(level)));
            case AllOf.ValueEffects all -> {
                for (EnchantmentValueEffect child : all.effects()) {
                    if (!add(steps, child, level)) {
                        return false;
                    }
                }
            }
            default -> {
                OptionalDouble factor = EraEnchantments.factor(effect, level);
                if (factor.isPresent()) {
                    steps.add(new AttackDamageBonus.Step(AttackDamageBonus.Kind.MULTIPLY, (float) factor.getAsDouble()));
                    return true;
                }
                return false; // remove_binomial (random) or a kind this code does not know.
            }
        }
        return true;
    }
}
