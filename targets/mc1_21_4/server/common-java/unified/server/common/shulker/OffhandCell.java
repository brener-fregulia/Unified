package unified.server.common.shulker;

import java.lang.invoke.VarHandle;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * SA3.5: where a player's offhand is stored (1.21.4 and earlier): {@code Inventory.offhand}, a vanilla list of one stack
 * on the exact JDK fixed-size array view, as the inventory itself. An empty offhand is {@code ItemStack.EMPTY}, never
 * null.
 */
final class OffhandCell {
    private static final VarHandle OFFHAND = VanillaStorage.field(Inventory.class, "offhand", "field_7544",
            NonNullList.class);

    private final List<ItemStack> items;

    private OffhandCell(List<ItemStack> items) {
        this.items = items;
    }

    static boolean available() {
        return OFFHAND != null;
    }

    /** The player's offhand, or null when it is not stored in exactly the known way. */
    static OffhandCell of(Inventory owner) {
        List<ItemStack> items = available() ? VanillaStorage.fixed(OFFHAND.get(owner), 1) : null;
        return items == null || items.getFirst() == null ? null : new OffhandCell(items);
    }

    ItemStack get() {
        return items.get(0);
    }

    boolean holdsNull() {
        return get() == null;
    }

    /** An array store: no callbacks. */
    void set(ItemStack stack) {
        items.set(0, stack);
    }

    boolean same(OffhandCell other) {
        return other != null && items == other.items;
    }
}
