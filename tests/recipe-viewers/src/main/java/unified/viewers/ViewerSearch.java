package unified.viewers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.qol.core.gui.GuiRect;
import unified.qol.feature.unifiedsearch.UnifiedSearchFeature;
import unified.qol.search.item.ItemSearchResources;
import unified.qol.search.item.ItemTerms;
import unified.qol.search.item.SearchLanguage;
import unified.qol.search.match.ItemMatcher;
import unified.qol.search.match.ItemQuery;
import unified.qol.search.match.SearchEntry;
import unified.qol.search.match.SearchGeneration;
import unified.qol.search.match.SearchMatch;
import unified.qol.search.match.SearchSnapshot;

/**
 * The viewer-independent half of the prototype. The viewers keep their own index, grammar and order; for one plain
 * search term this only answers which local item names Unified Search also finds, and the adapter adds those items.
 *
 * <p>Live switch: a client tick compares the feature switch, the item search generation (language, resources, tags)
 * and the viewer's item list with what the current data was built from; any change rebuilds it on the render thread
 * and runs the viewer's current search again. Matching reads one volatile immutable object, so REI's search threads
 * may use it.
 */
public final class ViewerSearch implements ClientModInitializer {
    static final Logger LOGGER = LoggerFactory.getLogger("unified_recipe_viewers_test");
    /** Loaded viewers' adapters. */
    static final List<Viewer> VIEWERS = new ArrayList<>();
    /** The areas the prototype asks viewers to keep free; set by the test. */
    static volatile List<GuiRect> exclusions = List.of();

    private record State(boolean active, long generation, int items) {
    }

    private record Prepared(SearchSnapshot<String> snapshot, Map<String, Set<String>> cache) {
    }

    private static final Map<Viewer, State> STATES = new HashMap<>();
    private static volatile Prepared prepared; // null: Unified Search is off or not ready
    static volatile int refreshes;

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(ViewerSearch::tick);
    }

    private static void tick(Minecraft minecraft) {
        if (minecraft.player == null) {
            return;
        }
        for (Viewer viewer : VIEWERS) {
            List<ItemStack> items = viewer.items();
            State now = new State(UnifiedSearchFeature.isActive(), ItemSearchResources.generation(), items.size());
            if (items.isEmpty() || now.equals(STATES.put(viewer, now))) {
                continue;
            }
            if (now.active()) {
                SearchLanguage language = ItemSearchResources.language();
                List<SearchEntry<String>> entries = new ArrayList<>(items.size());
                for (ItemStack stack : items) {
                    entries.add(ItemTerms.entry(key(stack), stack, language));
                }
                prepared = new Prepared(SearchSnapshot.of(entries, new SearchGeneration(now.generation(), 0)),
                        new java.util.concurrent.ConcurrentHashMap<>());
            } else {
                prepared = null;
            }
            refreshes++;
            LOGGER.info("[viewers] {}: search data for {} items, Unified Search {}, generation {}", viewer.name(),
                    items.size(), now.active() ? "on" : "off", now.generation());
            viewer.searchAgain();
        }
    }

    /** The name both viewers index for a stack: plain and lower case. */
    static String key(ItemStack stack) {
        return stack.getHoverName().getString().toLowerCase(Locale.ROOT);
    }

    /** Local names (lower case) of the items Unified Search finds for one plain term; empty while it is off. */
    static Set<String> names(String term) {
        Prepared current = prepared;
        if (current == null || term.isBlank()) {
            return Set.of();
        }
        return current.cache().computeIfAbsent(term, t -> {
            Set<String> names = new TreeSet<>();
            for (SearchMatch<String> match : ItemMatcher.search(current.snapshot(), ItemQuery.of(t), false).matches()) {
                names.add(match.entry().host());
            }
            return names;
        });
    }
}
