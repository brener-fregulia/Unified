package unified.server.paper;

import org.bukkit.block.BrewingStand;

/** Paper 1.21: the public API does not tell the recipe's total brewing time, so it is sent as 0, unknown. */
final class BrewTotal {
    private BrewTotal() {
    }

    static int of(BrewingStand stand) {
        return 0;
    }
}
