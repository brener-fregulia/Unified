package unified.server.paper;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.ShulkerBox;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import unified.protocol.NamespacedId;
import unified.protocol.capability.ShulkerBoxSummary;
import unified.protocol.server.Extracted;

/**
 * {@code unified:shulker_summary} on Paper (SC8), through the public API, with the shared rules of
 * {@link ShulkerBoxSummary#of}. Read-only and main thread only: the block state is a live view
 * ({@code getState(false)}), the box is never opened (no viewer, sound or game event) and a pending loot table is
 * never generated.
 *
 * <p>Access, conservatively (Paper cannot evaluate a lock's item predicate or vanilla's spawn-protection exemptions
 * without simulating an interaction): a locked box is withheld; so is one within the spawn-protection radius of the
 * main world for a player who is not an operator, and one outside the world border. Third-party protection plugins
 * are not consulted; the provider is therefore off unless the administrator opts in (CompanionConfig).
 */
final class ShulkerSummaryReader {
    private ShulkerSummaryReader() {
    }

    static boolean isShulkerBox(Block block) {
        return Tag.SHULKER_BOXES.isTagged(block.getType()) && block.getState(false) instanceof ShulkerBox;
    }

    static boolean mayView(Player player, Block block) {
        if (!(block.getState(false) instanceof ShulkerBox box) || box.isLocked()) {
            return false;
        }
        Location centre = block.getLocation().add(0.5, 0.5, 0.5);
        if (!block.getWorld().getWorldBorder().isInside(centre)) {
            return false;
        }
        return !underSpawnProtection(player, block);
    }

    static boolean underSpawnProtection(Player player, Block block) {
        Server server = player.getServer();
        int radius = server.getSpawnRadius();
        World main = server.getWorlds().isEmpty() ? null : server.getWorlds().getFirst();
        if (radius <= 0 || player.isOp() || main == null || !main.equals(block.getWorld())) {
            return false;
        }
        Location spawn = main.getSpawnLocation();
        return Math.max(Math.abs(block.getX() - spawn.getBlockX()), Math.abs(block.getZ() - spawn.getBlockZ()))
                <= radius;
    }

    /** The summary, or {@code null} for a box that is gone or whose loot table is still pending. */
    static Extracted read(Block block) {
        if (!(block.getState(false) instanceof ShulkerBox box) || box.hasLootTable()) {
            return null;
        }
        Inventory inventory = box.getInventory();
        List<ShulkerBoxSummary.Slot> slots = new ArrayList<>(inventory.getSize());
        for (int i = 0; i < inventory.getSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            slots.add(stack == null || stack.isEmpty() ? ShulkerBoxSummary.Slot.EMPTY
                    : new ShulkerBoxSummary.Slot(NamespacedId.parse(stack.getType().getKey().toString()),
                            stack.getAmount(), stack.getMaxStackSize()));
        }
        ShulkerBoxSummary summary = ShulkerBoxSummary.of(slots);
        return new Extracted(summary.revision(), summary.encode());
    }
}
