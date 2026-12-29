package unified.qol.viewer;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.registration.IAdvancedSearchRegistration;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.runtime.IJeiRuntime;
import mezz.jei.api.search.ISearchStorage;
import mezz.jei.api.search.ISearchStorageBuilder;
import mezz.jei.api.search.ISearchStorageBuilderFactory;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import unified.qol.core.gui.InventoryLayouts;
import unified.qol.core.gui.RecipeViewers;
import unified.qol.core.gui.RecipeViewers.SearchUse;
import unified.qol.feature.unifiedsearch.ViewerSearch;

/**
 * Optional JEI integration (RV3; unified-search-v1.md §17). Found only by JEI, through the {@code jei_mod_plugin}
 * entry point on Fabric and {@link JeiPlugin} on NeoForge and Forge, so without JEI this class, and every JEI type it
 * names, is never loaded; JEI is compile-only, never bundled, never required.
 *
 * <p>Search: {@code registerAdvancedSearch} wraps JEI's default storage of names. JEI's own results stay; for each term
 * the wrapper adds the elements whose name Unified Search also finds. JEI's grammar, order and every other index
 * ({@code @mod}, {@code #tag}, ...) are its own. JEI keeps one replacement: if another mod installs its storage after
 * Unified's, this one is simply not used and Unified Settings says so.
 */
@JeiPlugin
public final class UnifiedJeiPlugin implements IModPlugin, RecipeViewers.Viewer, ViewerSearch.Host {
    /** JEI's documented id of the index that plain terms are looked up in. */
    private static final String NAMES = "unprefixed";

    private final ViewerSearch search = ViewerSearch.attach("JEI", this);
    private volatile boolean storageUsed;
    private boolean areasRegistered;
    private @Nullable IJeiRuntime runtime;
    private long itemsVersion;

    public UnifiedJeiPlugin() {
        RecipeViewers.attach(RecipeViewers.JEI, this);
    }

    @Override
    public Identifier getPluginUid() {
        return Identifier.fromNamespaceAndPath("unified_client", "jei");
    }

    @Override
    public void registerAdvancedSearch(IAdvancedSearchRegistration registration) {
        storageUsed = false;
        registration.replaceSearchStorage(new Factory(registration.getDefaultSearchStorageBuilderFactory()));
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGenericGuiContainerHandler(AbstractContainerScreen.class,
                new IGuiContainerHandler<AbstractContainerScreen<?>>() {
                    @Override
                    public List<Rect2i> getGuiExtraAreas(AbstractContainerScreen<?> screen) {
                        return InventoryLayouts.sideAreas(screen).stream()
                                .map(r -> new Rect2i(r.x(), r.y(), r.width(), r.height())).toList();
                    }
                });
        areasRegistered = true;
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime available) {
        runtime = available;
        itemsVersion++;
        available.getIngredientManager().registerIngredientListener(new IIngredientManager.IIngredientListener() {
            @Override
            public <V> void onIngredientsAdded(IIngredientHelper<V> helper, Collection<ITypedIngredient<V>> added) {
                itemsVersion++;
            }

            @Override
            public <V> void onIngredientsRemoved(IIngredientHelper<V> helper, Collection<ITypedIngredient<V>> removed) {
                itemsVersion++;
            }
        });
    }

    @Override
    public void onRuntimeUnavailable() {
        runtime = null;
        storageUsed = false;
        areasRegistered = false;
    }

    // ---- RecipeViewers.Viewer ----

    @Override
    public boolean searchShown() {
        return runtime != null && EraJei.list(runtime).isListDisplayed();
    }

    /** JEI answers its own Ctrl+F. */
    @Override
    public boolean focusSearch() {
        return false;
    }

    @Override
    public boolean avoidsSideAreas() {
        return areasRegistered;
    }

    @Override
    public SearchUse searchUse() {
        return runtime == null ? SearchUse.NOT_STARTED : storageUsed && !search.failed() ? SearchUse.USED : SearchUse.UNAVAILABLE;
    }

    // ---- ViewerSearch.Host ----

    @Override
    public long itemsVersion() {
        return runtime == null || !storageUsed ? -1 : itemsVersion;
    }

    @Override
    public List<ItemStack> items() {
        return List.copyOf(runtime.getIngredientManager().getAllIngredients(VanillaTypes.ITEM_STACK));
    }

    @Override
    public boolean searching() {
        return !EraJei.filter(runtime).getFilterText().isBlank();
    }

    /** JEI keeps the result of the last text and has no public "search again": empty the text and restore it. */
    @Override
    public void searchAgain() {
        var filter = EraJei.filter(runtime);
        String text = filter.getFilterText();
        filter.setFilterText("");
        filter.setFilterText(text);
    }

    // ---- Storage ----

    private final class Factory implements ISearchStorageBuilderFactory {
        private final ISearchStorageBuilderFactory jei;

        Factory(ISearchStorageBuilderFactory jei) {
            this.jei = jei;
        }

        @Override
        public <T> ISearchStorageBuilder<T> create() {
            return jei.create();
        }

        @Override
        public <T> ISearchStorageBuilder<T> create(String id) {
            if (!id.equals(NAMES)) {
                return jei.create(id);
            }
            storageUsed = true;
            return new NamesBuilder<>(jei.create(id), new HashMap<>(), search);
        }

        @Override
        public boolean supportsDeletion() {
            return jei.supportsDeletion();
        }
    }

    private record NamesBuilder<T>(ISearchStorageBuilder<T> jei, Map<String, Set<T>> byName, ViewerSearch search)
            implements ISearchStorageBuilder<T> {
        @Override
        public void put(String key, T value) {
            jei.put(key, value);
            remember(byName, key, value);
        }

        @Override
        public ISearchStorage<T> build() {
            return new Names<>(jei.build(), byName, search);
        }
    }

    private static <T> void remember(Map<String, Set<T>> byName, String key, T value) {
        byName.computeIfAbsent(ViewerSearch.key(key), k -> Collections.newSetFromMap(new IdentityHashMap<>()))
                .add(value);
    }

    /** JEI's storage plus which element was stored under which text; elements are compared by identity, as JEI does. */
    private record Names<T>(ISearchStorage<T> jei, Map<String, Set<T>> byName, ViewerSearch search)
            implements ISearchStorage<T> {
        @Override
        public void getSearchResults(String term, Consumer<Collection<T>> results) {
            boolean[] found = new boolean[1];
            jei.getSearchResults(term, part -> {
                found[0] |= !part.isEmpty();
                results.accept(part);
            });
            for (String name : search.find(term, found[0])) {
                Set<T> named = byName.get(name);
                if (named != null && !named.isEmpty()) {
                    results.accept(named);
                }
            }
        }

        @Override
        public void getAllElements(Consumer<Collection<T>> results) {
            jei.getAllElements(results);
        }

        @Override
        public void put(String key, T value) {
            jei.put(key, value);
            remember(byName, key, value);
        }

        @Override
        public boolean supportsDeletion() {
            return jei.supportsDeletion();
        }

        @Override
        public boolean removeAll(Collection<T> values) {
            if (!jei.removeAll(values)) {
                return false;
            }
            byName.values().removeIf(named -> {
                values.forEach(named::remove);
                return named.isEmpty();
            });
            return true;
        }

        @Override
        public String statistics() {
            return jei.statistics();
        }
    }
}
