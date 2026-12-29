package unified.server.paper;

import org.bukkit.block.BrewingStand;

/** The recipe's total brewing time, in Paper's public API since 1.21.1 (src/noBrewTotal is the form for 1.21). */
final class BrewTotal {
    private BrewTotal() {
    }

    static int of(BrewingStand stand) {
        return stand.getRecipeBrewTime();
    }
}
