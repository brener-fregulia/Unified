package unified.qol.viewer;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import me.shedaniel.rei.api.client.REIRuntime;
import me.shedaniel.rei.api.client.config.ConfigObject;
import me.shedaniel.rei.api.client.gui.widgets.TextField;
import me.shedaniel.rei.api.client.overlay.ScreenOverlay;
import me.shedaniel.rei.api.client.plugins.REIClientPlugin;
import me.shedaniel.rei.api.client.registry.entry.EntryRegistry;
import me.shedaniel.rei.api.client.search.method.InputMethod;
import me.shedaniel.rei.api.client.search.method.InputMethodRegistry;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import unified.qol.core.gui.RecipeViewers;
import unified.qol.core.gui.RecipeViewers.SearchUse;
import unified.qol.feature.unifiedsearch.ViewerSearch;

/**
 * Optional REI integration (RV3; unified-search-v1.md §17). Found only by REI, through the {@code rei_client} entry point
 * on Fabric and an annotated subclass on NeoForge, so without REI this class, and every REI type it names, is never
 * loaded; REI is compile-only, never bundled, never required.
 *
 * <p>Search: an {@link InputMethod} the player may choose in REI (Q-RV2); Unified never writes REI's configuration. It
 * matches what REI's default method matches and, with Unified Search on, also the names Unified Search finds. REI's
 * grammar, order and other filters are its own.
 */
public class UnifiedReiPlugin implements REIClientPlugin, RecipeViewers.Viewer, ViewerSearch.Host {
    public static final Identifier METHOD = Identifier.fromNamespaceAndPath("unified_client", "unified_search");

    private final ViewerSearch search = ViewerSearch.attach("REI", this);
    /** Whether a submenu of REI's own filter button, where a method is chosen, ends the game (§18.4, Q-REI). */
    private final boolean menuCrashes;
    /** How often REI (re)started its registries; its item list is new each time. */
    private volatile int starts;

    public UnifiedReiPlugin() {
        this(false);
    }

    /**
     * @param menuCrashes then Unified offers no input method, so nothing leads the player into that menu. REI answers a
     *     choice saved earlier with its default method; Ctrl+F and the panels work as ever.
     */
    public UnifiedReiPlugin(boolean menuCrashes) {
        this.menuCrashes = menuCrashes;
        RecipeViewers.attach(RecipeViewers.REI, this);
    }

    @Override
    public void registerInputMethods(InputMethodRegistry registry) {
        starts++;
        if (!menuCrashes) {
            registry.add(METHOD, new Method(search));
        }
    }

    /** One filter per typed term: the term as REI matches it, and the names Unified Search finds for it. */
    private record Term(String text, Set<String> names) {
    }

    private record Method(ViewerSearch search) implements InputMethod<Term> {
        /** REI lists a method only for the languages it names. */
        @Override
        public List<Locale> getMatchingLocales() {
            return InputMethod.getAllLocales();
        }

        @Override
        public Iterable<Term> expendFilter(String filter) {
            return List.of(new Term(filter, search.find(filter, false)));
        }

        @Override
        public boolean contains(String text, Term term) {
            return text.contains(term.text())
                    || !term.names().isEmpty() && term.names().contains(ViewerSearch.key(text));
        }

        @Override
        public CompletableFuture<Void> prepare(Executor executor) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<Void> dispose(Executor executor) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public Component getName() {
            return Component.translatable("qol_unified.unified_search.rei.name");
        }

        @Override
        public Component getDescription() {
            return Component.translatable("qol_unified.unified_search.rei.description");
        }
    }

    // ---- RecipeViewers.Viewer ----

    @Override
    public boolean searchShown() {
        REIRuntime rei = REIRuntime.getInstance();
        return rei.isOverlayVisible() && rei.getOverlay().isPresent() && rei.getSearchTextField() != null;
    }

    @Override
    public boolean focusSearch() {
        REIRuntime rei = REIRuntime.getInstance();
        TextField field = rei.getSearchTextField();
        ScreenOverlay overlay = rei.getOverlay().orElse(null);
        if (overlay == null || !(field instanceof GuiEventListener listener)) {
            return false;
        }
        field.setFocused(true);
        overlay.setFocused(listener); // the overlay passes typed text to its focused child
        return field.isFocused();
    }

    /**
     * No: REI 26.3.825 and 26.4 keep an invisible warnings box over the upper left margin that takes every click in it,
     * whatever the exclusion zones say, so a control there would look fine and not answer.
     */
    @Override
    public boolean avoidsSideAreas() {
        return false;
    }

    @Override
    public SearchUse searchUse() {
        if (menuCrashes) {
            return SearchUse.VIEWER_FAULT;
        }
        return search.failed() ? SearchUse.UNAVAILABLE : chosen() ? SearchUse.USED : SearchUse.PLAYER_CHOICE;
    }

    private static boolean chosen() {
        return METHOD.equals(ConfigObject.getInstance().getInputMethodId());
    }

    // ---- ViewerSearch.Host ----

    /** Also changes with the player's choice of input method: REI itself keeps the results of the former one. */
    @Override
    public long itemsVersion() {
        EntryRegistry registry = EntryRegistry.getInstance();
        return menuCrashes || starts == 0 || registry.isReloading() || registry.size() == 0 ? -1
                : (((long) starts << 32) + registry.size()) * 2 + (chosen() ? 1 : 0);
    }

    @Override
    public List<ItemStack> items() {
        return EntryRegistry.getInstance().getEntryStacks().filter(e -> e.getValue() instanceof ItemStack)
                .map(e -> (ItemStack) e.getValue()).toList();
    }

    @Override
    public boolean searching() {
        TextField field = REIRuntime.getInstance().getSearchTextField();
        return field != null && !field.getText().isBlank();
    }

    /** REI compiles a text once, with the input method of that moment: empty the text and restore it, as for JEI. */
    @Override
    public void searchAgain() {
        TextField field = REIRuntime.getInstance().getSearchTextField();
        String text = field.getText();
        field.setText("");
        field.setText(text);
    }
}
