package unified.server.paper;

import org.bukkit.ServerTickManager;
import org.bukkit.block.Beehive;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.BrewingStand;
import org.bukkit.block.Furnace;
import org.bukkit.block.Lectern;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.WritableBookMeta;
import unified.protocol.capability.BlockProgress;
import unified.protocol.server.Extracted;

/**
 * {@code unified:block_progress} on Paper (TI-B1), public API only. Fields the API lacks stay absent
 * [Approved 2026-12-13, D6]: a furnace's total burn time is sent as 0 (unknown) and comparators are not eligible.
 * States are taken with {@code getState(false)} (a live view, no copy). The lectern's page count comes from
 * {@link WritableBookMeta#getPageCount()}; no page text is read or sent. Main thread only; read-only.
 */
final class BlockProgressReader {
    private BlockProgressReader() {
    }

    /** Blocks of the capability; a comparator is one, but Paper cannot read it, see {@link #readable}. */
    static boolean eligible(Block block) {
        BlockState state = block.getState(false);
        return state instanceof Furnace || state instanceof BrewingStand || state instanceof Beehive
                || state instanceof Lectern || state instanceof org.bukkit.block.Comparator;
    }

    /**
     * False for a comparator: its output has no public API (D6), so the query is answered DENIED and the client does
     * not ask about that target again while it keeps looking at it, instead of retrying an UNAVAILABLE answer.
     */
    static boolean readable(Block block) {
        return !(block.getState(false) instanceof org.bukkit.block.Comparator);
    }

    static Extracted read(Block block, ServerTickManager ticks) {
        BlockProgress progress = progress(block, ticks);
        return progress == null ? null : new Extracted(progress.revision(), progress.encode());
    }

    static BlockProgress progress(Block block, ServerTickManager ticks) {
        long now = block.getWorld().getGameTime();
        boolean frozen = ticks.isFrozen() && !ticks.isStepping();
        return switch (block.getState(false)) {
            case Furnace f -> BlockProgress.furnace(now, frozen, f.getBurnTime(), 0, f.getCookTime(),
                    f.getCookTimeTotal());
            case BrewingStand s -> BlockProgress.brewing(now, frozen, s.getFuelLevel(), s.getBrewingTime(),
                    s.getRecipeBrewTime());
            case Beehive h -> {
                int capacity = Math.clamp(h.getMaxEntities(), 1, 255);
                yield new BlockProgress.Hive(Math.clamp(h.getEntityCount(), 0, capacity), capacity);
            }
            case Lectern l -> lectern(l);
            default -> null;
        };
    }

    private static BlockProgress lectern(Lectern lectern) {
        ItemStack book = lectern.getInventory().getItem(0);
        if (book == null || book.isEmpty()) {
            return new BlockProgress.Lectern(0, 0);
        }
        int pages = Math.max(1, book.getItemMeta() instanceof WritableBookMeta meta ? meta.getPageCount() : 0);
        return new BlockProgress.Lectern(Math.clamp(lectern.getPage(), 0, pages - 1), pages);
    }
}
