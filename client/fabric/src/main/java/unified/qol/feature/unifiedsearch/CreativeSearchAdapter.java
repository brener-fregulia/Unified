package unified.qol.feature.unifiedsearch;

import java.util.List;
import net.minecraft.client.multiplayer.SessionSearchTrees;
import net.minecraft.world.item.ItemStack;
import unified.qol.search.match.ItemMatcher;
import unified.qol.search.match.ItemQuery;
import unified.qol.search.match.SearchResult;
import unified.qol.search.match.SearchSnapshot;

/**
 * Creative inventory search (unified-search-v1.md §4.1). Called with vanilla's own result for the search tab; returns
 * it unchanged when the feature is off or the query is the host's (tag, identifier, empty), otherwise vanilla's
 * results first, in their order, followed by the Unified matches vanilla did not find. The fuzzy fallback runs only
 * when vanilla found nothing and no item matched strongly. A failure is logged once and leaves vanilla's result.
 */
public final class CreativeSearchAdapter {
    private CreativeSearchAdapter() {
    }

    public static List<ItemStack> results(SessionSearchTrees trees, String rawQuery, List<ItemStack> vanilla) {
        if (!UnifiedSearchFeature.isActive() || !SearchQueries.isPlainText(rawQuery)) {
            return vanilla;
        }
        try {
            SearchHost<ItemStack, SearchLanguage> host = ((UnifiedSearchTrees) trees).qolUnified$searchHosts().creative;
            long generation = UnifiedSearchResources.generation();
            SearchSnapshot<ItemStack> snapshot = host.snapshot(generation, UnifiedSearchResources.language());
            if (snapshot == null) {
                return vanilla;
            }
            SearchResult<ItemStack> unified = ItemMatcher.search(snapshot, ItemQuery.of(rawQuery), !vanilla.isEmpty());
            return ResultMerge.append(vanilla, unified);
        } catch (RuntimeException e) {
            SearchFailures.report("creative inventory", e);
            return vanilla;
        }
    }
}
