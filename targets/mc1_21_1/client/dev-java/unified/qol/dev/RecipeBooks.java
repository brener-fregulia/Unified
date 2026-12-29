package unified.qol.dev;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener;
import net.minecraft.world.item.ItemStack;
import unified.client.era.ClientEra;
import unified.qol.dev.mixin.RecipeBookComponentAccess;

/** The open screen's recipe book (1.21.1). */
final class RecipeBooks {
    private RecipeBooks() {
    }

    static RecipeBookComponent open(Minecraft mc) {
        return ((RecipeUpdateListener) ClientEra.screen(mc)).getRecipeBookComponent();
    }

    static boolean filtering(Minecraft mc) {
        RecipeBookComponentAccess book = (RecipeBookComponentAccess) open(mc);
        return mc.player.getRecipeBook().isFiltering(book.qolDev$menu());
    }

    static List<ItemStack> results(Minecraft mc, RecipeCollection collection) {
        return collection.getRecipes().stream()
                .map(recipe -> recipe.value().getResultItem(mc.level.registryAccess())).toList();
    }

    /** As vanilla's own button: the list is made again at once, or it would hold collections with nothing to draw. */
    static void toggleFiltering(Minecraft mc) {
        RecipeBookComponentAccess book = (RecipeBookComponentAccess) open(mc);
        book.qolDev$toggleFiltering();
        book.qolDev$updateCollections(false);
    }
}
