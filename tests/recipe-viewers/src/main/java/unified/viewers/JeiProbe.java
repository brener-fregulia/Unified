package unified.viewers;

import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.registration.IAdvancedSearchRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import unified.qol.core.gui.GuiRect;

/**
 * Observes JEI through its public API. With {@code -Dunified.viewers.replaceStorage=true} it also plays another mod that
 * replaces JEI's search storage after Unified (JEI keeps the last replacement; the run loads this mod last).
 */
@JeiPlugin // how JEI finds it on NeoForge and Forge
public final class JeiProbe implements IModPlugin, Viewer {
    private volatile IJeiRuntime runtime;
    private volatile int starts;

    public JeiProbe() {
        ALL.add(this);
    }

    @Override
    public Identifier getPluginUid() {
        return Identifier.fromNamespaceAndPath("zz_unified_viewers", "probe");
    }

    @Override
    public void registerAdvancedSearch(IAdvancedSearchRegistration registration) {
        if (Boolean.getBoolean("unified.viewers.replaceStorage")) {
            registration.replaceSearchStorage(registration.getDefaultSearchStorageBuilderFactory());
        }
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

    @Override
    public String name() {
        return "JEI";
    }

    @Override
    public String modId() {
        return "jei";
    }

    @Override
    public boolean ready() {
        return runtime != null;
    }

    @Override
    public String searchText() {
        return JeiGui.of(runtime).getIngredientFilter().getFilterText();
    }

    @Override
    public void search(String text) {
        JeiGui.of(runtime).getIngredientFilter().setFilterText(text);
    }

    @Override
    public List<ItemStack> results() {
        return JeiGui.of(runtime).getIngredientFilter().getFilteredItemStacks();
    }

    @Override
    public boolean searchFocused() {
        return JeiGui.of(runtime).getIngredientListOverlay().hasKeyboardFocus();
    }

    @Override
    public GuiRect panel() {
        var overlay = JeiGui.of(runtime).getIngredientListOverlay();
        ScreenRectangle b = JeiGui.bounds(overlay);
        return !overlay.isListDisplayed() || b.width() <= 0 ? null
                : new GuiRect(b.left(), b.top(), b.width(), b.height());
    }

    @Override
    public List<GuiRect> otherAreas() {
        var bookmarks = JeiGui.of(runtime).getBookmarkOverlay();
        ScreenRectangle b = JeiGui.bounds(bookmarks);
        return !JeiGui.displayed(bookmarks) || b.width() <= 0 ? List.of()
                : List.of(new GuiRect(b.left(), b.top(), b.width(), b.height()));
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
        JeiGui.of(runtime).getRecipesGui().show(runtime.getJeiHelpers().getFocusFactory()
                .createFocus(role, VanillaTypes.ITEM_STACK, item));
    }

    @Override
    public boolean recipesOpen() {
        return JeiGui.recipesOpen(runtime);
    }

    @Override
    public int starts() {
        return starts;
    }
}
