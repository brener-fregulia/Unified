package unified.qol.feature.unifiedsearch;

import java.util.List;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** What the recipes of one recipe book collection make (1.21.1: the client has the recipes themselves). */
final class RecipeResults {
    private final RegistryAccess registries;

    RecipeResults(Level level) {
        this.registries = level.registryAccess();
    }

    List<ItemStack> of(RecipeCollection collection) {
        return collection.getRecipes().stream().map(recipe -> recipe.value().getResultItem(registries)).toList();
    }
}
