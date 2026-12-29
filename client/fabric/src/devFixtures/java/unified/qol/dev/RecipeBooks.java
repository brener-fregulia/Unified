package unified.qol.dev;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import unified.client.era.ClientEra;
import unified.qol.dev.mixin.RecipeBookComponentAccess;
import unified.qol.dev.mixin.RecipeBookScreenAccess;

/** The open screen's recipe book, whose Minecraft form is another one in 1.21.1. */
final class RecipeBooks {
    private RecipeBooks() {
    }

    static RecipeBookComponent<?> open(Minecraft mc) {
        return ((RecipeBookScreenAccess) ClientEra.screen(mc)).qolDev$recipeBook();
    }

    static boolean filtering(Minecraft mc) {
        return ((RecipeBookComponentAccess) open(mc)).qolDev$isFiltering();
    }

    static List<ItemStack> results(Minecraft mc, RecipeCollection collection) {
        var context = SlotDisplayContext.fromLevel(mc.level);
        return collection.getRecipes().stream().flatMap(recipe -> recipe.resultItems(context).stream()).toList();
    }

    static void toggleFiltering(Minecraft mc) {
        ((RecipeBookComponentAccess) open(mc)).qolDev$toggleFiltering();
    }
}
