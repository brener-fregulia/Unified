package unified.qol.core.item;

import net.minecraft.world.item.ItemStack;

/**
 * An item stack's durability as vanilla defines it, shared by Armor HUD and Enhanced Item Tooltip (FR1). Only
 * damageable stacks have one ({@link ItemStack#isDamageableItem()}: a maximum damage, a damage value and no
 * Unbreakable component), so nothing fictitious is ever shown for other items. Read on the client thread.
 */
public final class ItemDurability {
    private ItemDurability() {
    }

    /** Whether {@code stack} has a durability at all (tools, weapons, armor, Elytra, modded damageable items). */
    public static boolean applies(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.isDamageableItem();
    }

    /** Remaining uses of a damageable stack: maximum damage minus damage, as vanilla's F3+H line shows it. */
    public static int remaining(ItemStack stack) {
        return remaining(stack.getMaxDamage(), stack.getDamageValue());
    }

    public static int max(ItemStack stack) {
        return stack.getMaxDamage();
    }

    /** {@code max - damage}, never negative and never above {@code max} (malformed components stay bounded). */
    public static int remaining(int max, int damage) {
        if (max <= 0) {
            return 0;
        }
        return Math.clamp((long) max - damage, 0, max);
    }
}
