package unified.qol.feature.unifiedsearch;

import unified.qol.search.item.SearchLanguage;
import unified.qol.search.item.ItemSearchResources;
import unified.qol.search.item.ItemQuerySyntax;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.IntPredicate;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.client.multiplayer.SessionSearchTrees;
import unified.qol.search.match.ItemMatcher;
import unified.qol.search.match.ItemQuery;
import unified.qol.search.match.SearchResult;
import unified.qol.search.match.SearchSnapshot;

/**
 * Recipe book search (unified-search-v1.md §4.2). Called with vanilla's search result and the collections vanilla is
 * about to filter by it: the selected tab's known collections with a recipe usable here ({@code hasAnySelected}).
 * Only those, and with the craftable filter on only craftable ones, are eligible: they alone may be added and they
 * alone decide whether vanilla "found something" and whether the fuzzy fallback runs. Vanilla then keeps its own
 * order, tabs and filters; Unified only widens the set of matching collections. Nothing is unlocked or invented: a
 * collection the book does not hold cannot be in the snapshot, and one vanilla would not show is never eligible.
 */
public final class RecipeBookSearchAdapter {
    private RecipeBookSearchAdapter() {
    }

    public static List<RecipeCollection> results(SessionSearchTrees trees, String rawQuery,
            List<RecipeCollection> vanilla, List<RecipeCollection> shown, boolean craftableOnly) {
        if (!UnifiedSearchFeature.isActive() || !ItemQuerySyntax.isPlainText(rawQuery)) {
            return vanilla;
        }
        try {
            SearchHosts hosts = ((UnifiedSearchTrees) trees).qolUnified$searchHosts();
            SearchHost<RecipeCollection, SearchLanguage> host = hosts.recipes;
            long generation = ItemSearchResources.generation();
            SearchSnapshot<RecipeCollection> snapshot = host.snapshot(generation, ItemSearchResources.language());
            if (snapshot == null) {
                return vanilla;
            }
            Set<RecipeCollection> allowed = Collections.newSetFromMap(new IdentityHashMap<>());
            allowed.addAll(shown);
            boolean vanillaFound = false;
            for (RecipeCollection collection : vanilla) {
                if (eligible(collection, allowed, craftableOnly)) {
                    vanillaFound = true;
                    break;
                }
            }
            IntPredicate eligible = index -> eligible(snapshot.entries().get(index).host(), allowed, craftableOnly);
            SearchResult<RecipeCollection> unified = ItemMatcher.search(snapshot, ItemQuery.of(rawQuery), vanillaFound,
                    eligible);
            return ResultMerge.append(vanilla, unified);
        } catch (RuntimeException e) {
            SearchFailures.report("recipe book", e);
            return vanilla;
        }
    }

    static boolean eligible(RecipeCollection collection, Set<RecipeCollection> allowed, boolean craftableOnly) {
        return allowed.contains(collection) && (!craftableOnly || collection.hasCraftable());
    }
}
