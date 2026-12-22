package unified.viewers;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import me.shedaniel.math.Rectangle;
import me.shedaniel.rei.api.client.REIRuntime;
import me.shedaniel.rei.api.client.gui.widgets.TextField;
import me.shedaniel.rei.api.client.gui.widgets.WidgetWithBounds;
import me.shedaniel.rei.api.client.plugins.REIClientPlugin;
import me.shedaniel.rei.api.client.registry.entry.EntryRegistry;
import me.shedaniel.rei.api.client.registry.screen.ExclusionZones;
import me.shedaniel.rei.api.client.search.method.InputMethod;
import me.shedaniel.rei.api.client.search.method.InputMethodRegistry;
import me.shedaniel.rei.api.client.view.ViewSearchBuilder;
import me.shedaniel.rei.api.common.entry.EntryStack;
import me.shedaniel.rei.api.common.entry.type.VanillaEntryTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import unified.qol.core.gui.GuiRect;

/**
 * REI: an input method (public, marked experimental) turns a typed term into one filter: the term itself, or a name
 * Unified Search finds for it. REI's grammar, order and other argument types are untouched. REI applies only the one
 * input method the player selected in REI's settings.
 */
public final class ReiPrototype implements REIClientPlugin, Viewer {
    static final Identifier METHOD = Identifier.fromNamespaceAndPath("unified_viewers", "unified");
    private volatile int exclusionQueries;
    private volatile int starts;

    public ReiPrototype() {
        ViewerSearch.VIEWERS.add(this);
    }

    /** One filter per term: a set lookup per tested string instead of a loop over names. */
    record Filter(String text, Set<String> names) {
    }

    private static final class UnifiedMethod implements InputMethod<Filter> {
        @Override
        public List<Locale> getMatchingLocales() {
            return InputMethod.getAllLocales();
        }

        @Override
        public Iterable<Filter> expendFilter(String filter) {
            return List.of(new Filter(filter, ViewerSearch.names(filter)));
        }

        @Override
        public boolean contains(String text, Filter filter) {
            return text.contains(filter.text()) || filter.names().contains(text);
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
            return Component.literal("Unified (prototype)");
        }

        @Override
        public Component getDescription() {
            return Component.literal("Unified Search (prototype)");
        }
    }

    @Override
    public void registerInputMethods(InputMethodRegistry registry) {
        starts++;
        registry.add(METHOD, new UnifiedMethod());
    }

    @Override
    public void registerExclusionZones(ExclusionZones zones) {
        zones.register(AbstractContainerScreen.class, screen -> {
            exclusionQueries++;
            return ViewerSearch.exclusions.stream().map(r -> new Rectangle(r.x(), r.y(), r.width(), r.height())).toList();
        });
    }

    @Override
    public String name() {
        return "REI";
    }

    @Override
    public List<ItemStack> items() {
        EntryRegistry registry = EntryRegistry.getInstance();
        if (registry.isReloading()) {
            return List.of();
        }
        return registry.getEntryStacks().filter(e -> e.getValue() instanceof ItemStack)
                .map(e -> (ItemStack) e.getValue()).toList();
    }

    @Override
    public void searchAgain() {
        REIRuntime.getInstance().getOverlay().ifPresent(overlay -> overlay.queueReloadSearch());
    }

    @Override
    public void search(String text) {
        field().setText(text);
    }

    private static TextField field() {
        return REIRuntime.getInstance().getSearchTextField();
    }

    @Override
    public List<ItemStack> results() {
        return REIRuntime.getInstance().getOverlay().orElseThrow().getEntryList().getEntries()
                .filter(e -> e.getValue() instanceof ItemStack).map(e -> (ItemStack) e.getValue()).toList();
    }

    @Override
    public boolean searchFocused() {
        return field() != null && field().isFocused();
    }

    @Override
    public GuiRect panel() {
        var overlay = REIRuntime.getInstance().getOverlay();
        if (overlay.isEmpty() || !REIRuntime.getInstance().isOverlayVisible()) {
            return null;
        }
        Rectangle b = overlay.get().getBounds();
        return b.width <= 0 ? null : new GuiRect(b.x, b.y, b.width, b.height);
    }

    @Override
    public GuiRect searchField() {
        if (!(field() instanceof WidgetWithBounds widget)) {
            return null;
        }
        Rectangle b = widget.getBounds();
        return new GuiRect(b.x, b.y, b.width, b.height);
    }

    /** REI searches identifiers by default, so English words that are in them are found without Unified. */
    @Override
    public boolean findsAlone(String query) {
        return query.equals("elytra") || query.equals("picareta diamond");
    }

    @Override
    public void showRecipes(ItemStack item) {
        ViewSearchBuilder.builder().addRecipesFor(EntryStack.of(VanillaEntryTypes.ITEM, item)).open();
    }

    @Override
    public void showUses(ItemStack item) {
        ViewSearchBuilder.builder().addUsagesFor(EntryStack.of(VanillaEntryTypes.ITEM, item)).open();
    }

    @Override
    public boolean recipesOpen() {
        Screen screen = Minecraft.getInstance().gui.screen();
        return screen != null && screen.getClass().getName().startsWith("me.shedaniel.rei.");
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
