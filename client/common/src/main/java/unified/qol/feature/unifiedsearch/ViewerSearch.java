package unified.qol.feature.unifiedsearch;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import unified.client.LoaderHooks;
import unified.qol.search.item.ItemSearchResources;
import unified.qol.search.item.ItemTerms;
import unified.qol.search.item.SearchLanguage;
import unified.qol.search.match.SearchEntry;
import unified.qol.search.match.SearchGeneration;
import unified.qol.search.match.SearchSnapshot;

/**
 * Unified Search inside one recipe viewer (unified-search-v1.md §17, RV3). The viewer keeps its index, grammar, order
 * and results; its adapter asks {@link #find} for each search term and adds the items with the returned names. With the
 * feature off the answer is always empty, so the viewer behaves as if Unified were not there.
 *
 * <p><b>Live.</b> Each client tick compares the switch, the item search generation (language, resources, tags) and the
 * viewer's items with what the prepared names were built from. A change drops them and, when there is a search text,
 * runs that search again; nothing of the viewer is reloaded.
 *
 * <p><b>Lazy.</b> Names are prepared on the first search that needs them, on the client thread. A search on another
 * thread (REI) that finds nothing prepared gets an empty answer and is repeated by the next tick.
 */
public final class ViewerSearch {
    /** The viewer, through its public API. Client thread. */
    public interface Host {
        /** Changes when {@link #items} does; negative while the viewer is not ready. */
        long itemsVersion();

        List<ItemStack> items();

        /** Whether there is a search text whose results are worth refreshing. */
        boolean searching();

        /** Runs the current search again, with the text unchanged. */
        void searchAgain();
    }

    private record State(boolean active, long generation, long items) {
    }

    /** A viewer may attach on its own thread while the client ticks. */
    private static final List<ViewerSearch> ALL = new CopyOnWriteArrayList<>();

    private final String name;
    private final Host host;
    private @Nullable State state;
    private volatile @Nullable TermNames names;
    private volatile boolean wanted;
    private volatile boolean failed;

    private ViewerSearch(String name, Host host) {
        this.name = name;
        this.host = host;
    }

    /** Called once at client start. A viewer may attach before it (REI on 1.21.11) or after it. */
    static void registerHooks() {
        LoaderHooks.get().onTick(minecraft -> ALL.forEach(ViewerSearch::tick));
    }

    /** Once per viewer, from its entry point; needs nothing of Unified Client to be started. */
    public static ViewerSearch attach(String name, Host host) {
        ViewerSearch search = new ViewerSearch(name, host);
        ALL.add(search);
        return search;
    }

    /** The comparable form of a name the viewer indexes; {@link #find} returns names in this form. */
    public static String key(String name) {
        return TermNames.key(name);
    }

    /**
     * The names Unified Search finds for one term of the viewer's search; empty while the feature is off. Any thread.
     *
     * @param viewerHasResults whether the viewer itself found something for the term (then no typo is forgiven)
     */
    public Set<String> find(String term, boolean viewerHasResults) {
        if (!UnifiedSearchFeature.isActive() || failed) {
            return Set.of();
        }
        try {
            TermNames current = names;
            if (current == null) {
                if (Minecraft.getInstance().isSameThread()) {
                    current = prepare();
                }
                if (current == null) {
                    wanted = true;
                    return Set.of();
                }
            }
            return current.find(term, viewerHasResults);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return Set.of();
        }
    }

    /** Whether the integration stopped for this session; the viewer keeps its own search. */
    public boolean failed() {
        return failed;
    }

    /** A viewer version with another API, or a fault here: logged once, then Unified adds nothing to this viewer. */
    private void fail(Throwable e) {
        failed = true;
        names = null;
        SearchFailures.report(name, e);
    }

    private void tick() {
        if (failed) {
            return;
        }
        try {
            State now = new State(UnifiedSearchFeature.isActive(), ItemSearchResources.generation(),
                    host.itemsVersion());
            if (now.items() < 0) {
                return; // not started, or reloading: what is prepared is checked again when it is back
            }
            boolean changed = !now.equals(state);
            if (!changed && !wanted) {
                return;
            }
            boolean first = state == null;
            state = now;
            if (changed) {
                names = null;
            }
            boolean repeat = wanted || !first;
            wanted = false;
            if (repeat && host.searching()) {
                if (now.active() && names == null) {
                    prepare();
                }
                host.searchAgain();
            }
        } catch (RuntimeException | LinkageError e) {
            fail(e);
        }
    }

    /** Null while the viewer is not ready. */
    private @Nullable TermNames prepare() {
        long version = host.itemsVersion();
        if (version < 0) {
            return null;
        }
        long generation = ItemSearchResources.generation();
        SearchLanguage language = ItemSearchResources.language();
        List<ItemStack> items = host.items();
        List<SearchEntry<String>> entries = new ArrayList<>(items.size());
        for (ItemStack stack : items) {
            String shown = ChatFormatting.stripFormatting(stack.getHoverName().getString());
            entries.add(ItemTerms.entry(key(shown), stack, language));
        }
        // The state the names belong to: a later tick that sees another one drops them.
        state = new State(true, generation, version);
        TermNames prepared = new TermNames(SearchSnapshot.of(entries, new SearchGeneration(generation, version)));
        names = prepared;
        return prepared;
    }

    /** How many searches are attached: one for each viewer, however often it reloads (game tests). */
    public static int attached() {
        return ALL.size();
    }

    /** Whether names are prepared now (game tests). */
    public boolean prepared() {
        return names != null;
    }
}
