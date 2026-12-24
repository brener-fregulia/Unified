package unified.qol.feature.unifiedsearch;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;
import unified.qol.search.item.ItemTerms;
import unified.qol.search.item.SearchLanguage;
import unified.qol.search.match.SearchEntry;

/** The two vanilla hosts' entries (unified-search-v1.md §4.1, §4.2), built with the shared {@link ItemTerms}. */
final class HostEntries {
    private HostEntries() {
    }

    /** One entry per creative search-tab stack, in tab order; the stack itself is the host entry. */
    static List<SearchEntry<ItemStack>> creative(List<ItemStack> items, SearchLanguage language) {
        List<SearchEntry<ItemStack>> out = new ArrayList<>(items.size());
        for (ItemStack stack : items) {
            out.add(ItemTerms.entry(stack, stack, language));
        }
        return out;
    }

    /**
     * One entry per distinct result item of each recipe collection, in the book's order (vanilla's recipe search
     * indexes the result items' tooltips the same way). The collection is the host entry.
     */
    static List<SearchEntry<RecipeCollection>> recipes(List<RecipeCollection> collections, ContextMap context,
            SearchLanguage language) {
        List<SearchEntry<RecipeCollection>> out = new ArrayList<>(collections.size() * 2);
        Set<String> seen = new HashSet<>();
        for (RecipeCollection collection : collections) {
            seen.clear();
            for (RecipeDisplayEntry recipe : collection.getRecipes()) {
                for (ItemStack result : recipe.resultItems(context)) {
                    if (result.isEmpty()) {
                        continue;
                    }
                    SearchEntry<RecipeCollection> entry = ItemTerms.entry(collection, result, language);
                    if (seen.add(entry.itemId() + '\n' + entry.fields())) {
                        out.add(entry);
                    }
                }
            }
        }
        return out;
    }

}
