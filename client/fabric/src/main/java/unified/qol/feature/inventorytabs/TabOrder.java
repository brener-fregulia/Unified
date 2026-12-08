package unified.qol.feature.inventorytabs;

import java.util.Comparator;
import net.minecraft.core.BlockPos;

/**
 * Tab order (§8.1, revised 2026-12-01): by world position only, so the same containers are always in the same order,
 * whichever is open and wherever the player stands. Positions are canonical (a double chest's smaller half), sorted by
 * X, then Z, then Y. The level is implicit: discovery reads only the player's level.
 */
public final class TabOrder {
    public static final Comparator<BlockPos> POSITION = Comparator.comparingInt((BlockPos p) -> p.getX())
            .thenComparingInt(p -> p.getZ()).thenComparingInt(p -> p.getY());

    private TabOrder() {
    }
}
