package unified.qol.core.era;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** The item vanilla's pick block gives for a block, without its data (1.21.3). */
public final class EraItems {
    private EraItems() {
    }

    public static ItemStack of(Level level, BlockPos pos, BlockState state) {
        return state.getBlock().getCloneItemStack(level, pos, state);
    }
}
