package unified.server.runtimetest.sa2;

import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Test-only replacements for hotbar slot 1. */
final class UnsafeSlots {
    private UnsafeSlots() {}

    static Slot alias(Slot original) {
        return new Slot(original.container, 0, original.x, original.y, original.getSection());
    }

    static Slot rejecting(Slot original) {
        return new Slot(original.container, 1, original.x, original.y, original.getSection()) {
            @Override
            public void set(ItemStack value) {
                throw new IllegalStateException("persistent setter");
            }
        };
    }
}
