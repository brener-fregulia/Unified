package unified.qol.dev.mixin;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeBookPage;
import net.minecraft.world.inventory.RecipeBookMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Development-only (Unified Search game test): the recipe book's search box and page, its own search update (what
 * typing calls) and its craftable filter toggle (what the filter button calls).
 */
@Mixin(RecipeBookComponent.class)
public interface RecipeBookComponentAccess {
    @Accessor("searchBox")
    EditBox qolDev$searchBox();

    @Accessor("recipeBookPage")
    RecipeBookPage qolDev$page();

    @Invoker("checkSearchStringUpdate")
    void qolDev$checkSearchStringUpdate();

    @Invoker("updateCollections")
    void qolDev$updateCollections(boolean resetPage);

    @Invoker("toggleFiltering")
    boolean qolDev$toggleFiltering();

    @Accessor("menu")
    RecipeBookMenu<?, ?> qolDev$menu();
}
