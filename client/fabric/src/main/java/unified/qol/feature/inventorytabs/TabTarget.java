package unified.qol.feature.inventorytabs;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * One container tab (inventory-tabs-v1.md §7). {@code key} is the stable identity within a screen session: the block's
 * position, or for a double chest the smaller of its two positions, so both halves are one tab. {@code click} is the
 * half that is in reach and nearest; it is the block the request names. Nothing about the contents is known.
 *
 * <p>{@code key == null} is the player's own inventory tab.
 */
public record TabTarget(BlockPos key, BlockPos click, ItemStack icon, Component name, double distance) {
    static final TabTarget PLAYER = new TabTarget(null, null, ItemStack.EMPTY, Component.empty(), 0);

    public boolean isPlayer() {
        return key == null;
    }
}
