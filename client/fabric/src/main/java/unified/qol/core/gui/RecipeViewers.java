package unified.qol.core.gui;

import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Whether a recipe viewer (JEI, REI or EMI) is installed. Shared through the Core: Inventory Search leaves Ctrl+F to
 * it, and Inventory Tabs keeps clear of its side panels (SA3.4, Q-SA32-3). Detection only; no integration.
 */
public final class RecipeViewers {
    /** Fabric mod ids of the recipe viewers (inventory-search specification, unchanged). */
    public static final List<String> IDS = List.of("jei", "roughlyenoughitems", "emi");

    private static Boolean present;

    private RecipeViewers() {
    }

    public static boolean present() {
        if (present == null) {
            present = IDS.stream().anyMatch(FabricLoader.getInstance()::isModLoaded);
        }
        return present;
    }
}
