package unified.qol.feature.itemtooltip;

import java.text.NumberFormat;
import java.util.List;

/**
 * The arithmetic of an enchanted weapon's attack damage line (enhanced-item-tooltip-v1.md §10), Minecraft-free.
 *
 * <p>Vanilla's server ({@code EnchantmentHelper.modifyDamage}) runs every {@code minecraft:damage} effect of every
 * enchantment on the weapon, in the item's enchantment order, on one running value that starts at the attack damage:
 * add, multiply or set. {@link EnchantmentDamage} turns the effects that apply to every target into {@link Step}s;
 * this class runs them in the same order with the same {@code float} arithmetic, so the result is what the game
 * computes, never a hardcoded formula.
 */
public final class AttackDamageBonus {
    /** What one effect does to the running value. */
    public enum Kind {
        /** {@code value + amount} ({@code minecraft:add}). */
        ADD,
        /** {@code value × amount} ({@code minecraft:multiply}, {@code minecraft:exponential}). */
        MULTIPLY,
        /** {@code amount} ({@code minecraft:set}). */
        SET
    }

    /** One effect, already evaluated at the enchantment's level. */
    public record Step(Kind kind, float amount) {
    }

    private AttackDamageBonus() {
    }

    /** The attack damage after every step, starting from {@code base}. */
    public static float apply(float base, List<Step> steps) {
        float value = base;
        for (Step step : steps) {
            value = switch (step.kind()) {
                case ADD -> value + step.amount();
                case MULTIPLY -> value * step.amount();
                case SET -> step.amount();
            };
        }
        return value;
    }

    /**
     * Base, signed bonus ({@code "+ 2.5"}, {@code "- 1"}) and total in {@code format} (the tooltip passes vanilla's
     * attribute format, {@code #.##}: 8 stays 8, 2.5 stays 2.5), or {@code null} when the bonus rounds to nothing or a
     * value is not finite; then vanilla's line stays.
     */
    public static String[] parts(float base, float total, NumberFormat format) {
        double bonus = (double) total - base;
        if (!Float.isFinite(base) || !Float.isFinite(total)) {
            return null;
        }
        String amount = format.format(Math.abs(bonus));
        if (amount.equals("0")) {
            return null;
        }
        return new String[] {format.format(base), (bonus > 0 ? "+ " : "- ") + amount, format.format(total)};
    }
}
