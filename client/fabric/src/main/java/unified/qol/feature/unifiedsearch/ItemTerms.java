package unified.qol.feature.unifiedsearch;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;
import org.jspecify.annotations.Nullable;
import unified.qol.search.match.SearchEntry;

/**
 * Item stacks to searchable entries (unified-search-v1.md §5.1, §6.2). Local names: the name the game shows (a custom
 * name or written book title when there is one) and the item's own name when it differs. English: the item name
 * resolved in English ({@link EnglishNames}), never a custom name. Aliases: the catalog's, for the item id and the
 * active language, then neutral ones. Nothing is changed on the stack.
 */
final class ItemTerms {
    private ItemTerms() {
    }

    static <K> SearchEntry<K> entry(K host, ItemStack stack, SearchLanguage language) {
        String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        Component itemName = stack.getItemName();
        EnglishNames english = language.english();
        String englishName = english == null ? null : english.resolve(itemName);
        return SearchEntry.of(host, itemId, Arrays.asList(plain(stack.getHoverName()), plain(itemName)), englishName,
                language.aliases().aliasesFor(itemId, language.code()));
    }

    /** One entry per creative search-tab stack, in tab order; the stack itself is the host entry. */
    static List<SearchEntry<ItemStack>> creative(List<ItemStack> items, SearchLanguage language) {
        List<SearchEntry<ItemStack>> out = new ArrayList<>(items.size());
        for (ItemStack stack : items) {
            out.add(entry(stack, stack, language));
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
                    SearchEntry<RecipeCollection> entry = entry(collection, result, language);
                    if (seen.add(entry.itemId() + '\n' + entry.fields())) {
                        out.add(entry);
                    }
                }
            }
        }
        return out;
    }

    private static @Nullable String plain(Component name) {
        return ChatFormatting.stripFormatting(name.getString());
    }
}
