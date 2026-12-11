package unified.server.common;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import unified.protocol.NamespacedId;
import unified.protocol.capability.ShulkerBoxSummary;
import unified.protocol.server.Extracted;

/**
 * {@code unified:shulker_summary} (SC8): a summary of one already validated, loaded Shulker Box. Read-only; server
 * thread only. Never opens the box (no menu, no viewer count, no sound or game event), never unpacks a loot table,
 * never copies a stack beyond the summary's own fields.
 */
final class ShulkerSummaryProvider {
    private ShulkerSummaryProvider() {
    }

    /**
     * Whether {@code player} may see the box's contents by the access rules the server can check without side effects:
     * the box's own lock ({@code canOpen}, which also refuses spectators a box with pending loot), spawn protection and
     * the world border ({@code mayInteract}). Third-party protection is not consulted (see {@code CompanionConfig}).
     */
    static boolean mayView(ServerLevel level, ServerPlayer player, ShulkerBoxBlockEntity box) {
        return box.canOpen(player) && level.mayInteract(player, box.getBlockPos());
    }

    /** The summary, or {@code null} while a loot table is pending: reading the slots would generate the loot. */
    static Extracted read(ShulkerBoxBlockEntity box) {
        if (box.getLootTable() != null) {
            return null;
        }
        int size = box.getContainerSize();
        List<ShulkerBoxSummary.Slot> slots = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            // Safe: with no loot table, getItem does not unpack anything. The stack is only read, never kept.
            ItemStack stack = box.getItem(i);
            slots.add(stack.isEmpty() ? ShulkerBoxSummary.Slot.EMPTY
                    : new ShulkerBoxSummary.Slot(NamespacedId.parse(BuiltInRegistries.ITEM.getKey(stack.getItem())
                            .toString()), stack.getCount(), stack.getMaxStackSize()));
        }
        ShulkerBoxSummary summary = ShulkerBoxSummary.of(slots);
        byte[] data = summary.encode();
        return new Extracted(summary.revision(), data);
    }
}
