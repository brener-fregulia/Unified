package unified.qol.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import net.minecraft.client.ClientRecipeBook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.searchtree.SearchTree;
import net.minecraft.world.inventory.RecipeBookMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import unified.qol.feature.unifiedsearch.RecipeBookSearchAdapter;

/**
 * Unified Search in the recipe book (unified-search-v1.md §4.2; Q-USR10 [Approved 2026-12-10]): wraps the one
 * {@code SearchTree.search} call of {@code updateCollections}. At that call vanilla has already narrowed the selected
 * tab's collections to those with a usable recipe (the second {@code List} local); in 1.21.1 the craftable
 * filter is asked of the book, as vanilla does right after the search. Both are read, not changed.
 */
@Mixin(RecipeBookComponent.class)
abstract class RecipeBookSearchMixin {
    @Shadow
    private ClientRecipeBook book;
    @Shadow
    protected RecipeBookMenu<?, ?> menu;

    @WrapOperation(method = "updateCollections", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/searchtree/SearchTree;search(Ljava/lang/String;)Ljava/util/List;"))
    private List<RecipeCollection> qolUnified$unifiedSearch(SearchTree<RecipeCollection> tree, String query,
            Operation<List<RecipeCollection>> original, @Local(ordinal = 1) List<RecipeCollection> shown,
            @Local String rawQuery) {
        List<RecipeCollection> vanilla = original.call(tree, query);
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null) {
            return vanilla;
        }
        return RecipeBookSearchAdapter.results(connection.searchTrees(), rawQuery, vanilla, shown,
                book.isFiltering(menu));
    }
}
