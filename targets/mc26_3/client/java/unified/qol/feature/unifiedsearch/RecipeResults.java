package unified.qol.feature.unifiedsearch;

import java.util.List;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.Level;

/** What the recipes of one recipe book collection make (version adapter). */
final class RecipeResults {
    private final ContextMap context;

    RecipeResults(Level level) {
        this.context = SlotDisplayContext.fromLevel(level);
    }

    List<ItemStack> of(RecipeCollection collection) {
        return collection.getRecipes().stream().flatMap(recipe -> recipe.resultItems(context).stream()).toList();
    }
}
