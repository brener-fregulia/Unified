package unified.qol.feature.unifiedsearch;

import java.util.List;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.Level;
import unified.qol.search.item.SearchLanguage;

/**
 * The two vanilla hosts of one connection (unified-search-v1.md §9). Their changes are the calls that rebuild the
 * game's own search trees: {@code SessionSearchTrees.updateCreativeTooltips} with the creative search tab's stacks
 * (the exact list vanilla's creative search indexes) and {@code updateRecipes} after the client recipe book rebuilt
 * its collections (joining, recipe unlocks, recipe book settings).
 */
public final class SearchHosts {
    final SearchHost<ItemStack, SearchLanguage> creative = new SearchHost<>();
    final SearchHost<RecipeCollection, SearchLanguage> recipes = new SearchHost<>();

    /** The creative search tab now holds {@code items} (an immutable copy made by vanilla). */
    public void creativeChanged(List<ItemStack> items) {
        creative.changed(language -> HostEntries.creative(items, language));
    }

    /** The recipe book now holds {@code collections}. */
    public void recipesChanged(List<RecipeCollection> collections, Level level) {
        List<RecipeCollection> copy = List.copyOf(collections);
        recipes.changed(language -> HostEntries.recipes(copy, SlotDisplayContext.fromLevel(level), language));
    }

    void drop() {
        creative.drop();
        recipes.drop();
    }
}
