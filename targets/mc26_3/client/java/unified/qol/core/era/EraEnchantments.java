package unified.qol.core.era;

import java.util.OptionalDouble;
import net.minecraft.world.item.enchantment.effects.EnchantmentValueEffect;
import net.minecraft.world.item.enchantment.effects.ScaleExponentially;

/** Since 1.21.11: {@code scale_exponentially}. */
public final class EraEnchantments {
    private EraEnchantments() {
    }

    /** The factor of an effect only some versions have, or empty for one this code does not know. */
    public static OptionalDouble factor(EnchantmentValueEffect effect, int level) {
        return effect instanceof ScaleExponentially scale
                ? OptionalDouble.of(Math.pow(scale.base().calculate(level), scale.exponent().calculate(level)))
                : OptionalDouble.empty();
    }
}
