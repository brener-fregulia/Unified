package unified.qol.core.era;

import java.util.OptionalDouble;
import net.minecraft.world.item.enchantment.effects.EnchantmentValueEffect;

/** 1.21.10 has no {@code scale_exponentially}. */
public final class EraEnchantments {
    private EraEnchantments() {
    }

    /** The factor of an effect only some versions have, or empty for one this code does not know. */
    public static OptionalDouble factor(EnchantmentValueEffect effect, int level) {
        return OptionalDouble.empty();
    }
}
