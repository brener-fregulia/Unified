package unified.viewers;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.handlers.IGlobalGuiHandler;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.registration.IAdvancedSearchRegistration;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IIngredientAliasRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import mezz.jei.api.search.ISearchStorage;
import mezz.jei.api.search.ISearchStorageBuilder;
import mezz.jei.api.search.ISearchStorageBuilderFactory;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import unified.qol.core.gui.GuiRect;

/**
 * JEI: {@code registerAdvancedSearch} wraps JEI's default name index. JEI's own results stay first; the wrapper adds
 * the elements whose name Unified Search also finds. Every other index ({@code @mod}, {@code #tag}, ...) is JEI's
 * default storage, untouched.
 */
public final class JeiPrototype implements IModPlugin, Viewer {
    /** A registration-only alias, to show that it cannot follow a switch. */
    static final String STATIC_ALIAS = "zzstaticalias";

    private volatile IJeiRuntime runtime;
    private volatile int exclusionQueries;
    private volatile int starts;

    public JeiPrototype() {
        ViewerSearch.VIEWERS.add(this);
    }

    @Override
    public Identifier getPluginUid() {
        return Identifier.fromNamespaceAndPath("unified_viewers", "prototype");
    }

    @Override
    public void registerIngredientAliases(IIngredientAliasRegistration registration) {
        registration.addAlias(VanillaTypes.ITEM_STACK, new ItemStack(Items.STICK), STATIC_ALIAS);
    }

    @Override
    public void registerAdvancedSearch(IAdvancedSearchRegistration registration) {
        registration.replaceSearchStorage(new Factory(registration.getDefaultSearchStorageBuilderFactory()));
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGlobalGuiHandler(new IGlobalGuiHandler() {
            @Override
            public Collection<Rect2i> getGuiExtraAreas() {
                exclusionQueries++;
                return ViewerSearch.exclusions.stream().map(r -> new Rect2i(r.x(), r.y(), r.width(), r.height()))
                        .toList();
            }
        });
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime available) {
        runtime = available;
        starts++;
    }

    @Override
    public void onRuntimeUnavailable() {
        runtime = null;
    }

    private record Factory(ISearchStorageBuilderFactory jei) implements ISearchStorageBuilderFactory {
        @Override
        public <T> ISearchStorageBuilder<T> create() {
            return jei.create();
        }

        @Override
        public <T> ISearchStorageBuilder<T> create(String id) {
            return id.equals("unprefixed") ? new Builder<>(jei.create(id), new HashMap<>()) : jei.create(id);
        }

        @Override
        public boolean supportsDeletion() {
            return jei.supportsDeletion();
        }
    }

    private record Builder<T>(ISearchStorageBuilder<T> jei, Map<String, Set<T>> names)
            implements ISearchStorageBuilder<T> {
        @Override
        public void put(String key, T value) {
            jei.put(key, value);
            remember(names, key, value);
        }

        @Override
        public ISearchStorage<T> build() {
            return new Storage<>(jei.build(), names);
        }
    }

    private static <T> void remember(Map<String, Set<T>> names, String key, T value) {
        names.computeIfAbsent(key.toLowerCase(Locale.ROOT), k -> Collections.newSetFromMap(new IdentityHashMap<>()))
                .add(value);
    }

    private record Storage<T>(ISearchStorage<T> jei, Map<String, Set<T>> names) implements ISearchStorage<T> {
        @Override
        public void getSearchResults(String token, Consumer<Collection<T>> results) {
            jei.getSearchResults(token, results);
            for (String name : ViewerSearch.names(token)) {
                Set<T> found = names.get(name);
                if (found != null) {
                    results.accept(found);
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
            remember(names, key, value);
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
            names.values().forEach(set -> values.forEach(set::remove));
            return true;
        }

        @Override
        public String statistics() {
            return jei.statistics() + " (Unified prototype: " + names.size() + " names)";
        }
    }

    @Override
    public String name() {
        return "JEI";
    }

    @Override
    public List<ItemStack> items() {
        IJeiRuntime r = runtime;
        return r == null ? List.of() : List.copyOf(r.getIngredientManager().getAllIngredients(VanillaTypes.ITEM_STACK));
    }

    /** JEI caches the result list per filter text and has no public "search again": change the text and restore it. */
    @Override
    public void searchAgain() {
        var filter = runtime.getGuiRuntime().getIngredientFilter();
        String text = filter.getFilterText();
        if (!text.isBlank()) {
            filter.setFilterText("");
            filter.setFilterText(text);
        }
    }

    @Override
    public void search(String text) {
        runtime.getGuiRuntime().getIngredientFilter().setFilterText(text);
    }

    @Override
    public List<ItemStack> results() {
        return runtime.getGuiRuntime().getIngredientFilter().getFilteredItemStacks();
    }

    @Override
    public boolean searchFocused() {
        return runtime.getGuiRuntime().getIngredientListOverlay().hasKeyboardFocus();
    }

    @Override
    public GuiRect panel() {
        var overlay = runtime.getGuiRuntime().getIngredientListOverlay();
        ScreenRectangle b = overlay.getBounds();
        return !overlay.isListDisplayed() || b.width() <= 0 ? null
                : new GuiRect(b.left(), b.top(), b.width(), b.height());
    }

    @Override
    public GuiRect searchField() {
        return null;
    }

    @Override
    public boolean findsAlone(String query) {
        return false;
    }

    @Override
    public void showRecipes(ItemStack item) {
        show(RecipeIngredientRole.OUTPUT, item);
    }

    @Override
    public void showUses(ItemStack item) {
        show(RecipeIngredientRole.INPUT, item);
    }

    private void show(RecipeIngredientRole role, ItemStack item) {
        runtime.getGuiRuntime().getRecipesGui().show(runtime.getJeiHelpers().getFocusFactory()
                .createFocus(role, VanillaTypes.ITEM_STACK, item));
    }

    @Override
    public boolean recipesOpen() {
        return runtime.getGuiRuntime().getRecipesGui().isOpen();
    }

    @Override
    public int exclusionQueries() {
        return exclusionQueries;
    }

    @Override
    public int starts() {
        return starts;
    }
}
