package unified.qol.mixin;

import java.util.List;
import net.minecraft.client.ClientRecipeBook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.SessionSearchTrees;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.qol.feature.unifiedsearch.SearchHosts;
import unified.qol.feature.unifiedsearch.UnifiedSearchTrees;

/**
 * Unified Search host events (unified-search-v1.md §9): the game rebuilds its creative and recipe search trees
 * exactly when their contents change, so those calls advance Unified's host generations. Only references are kept
 * (and a copy of the recipe collection list); nothing is prepared here, and the game's trees are untouched.
 */
@Mixin(SessionSearchTrees.class)
abstract class SessionSearchTreesMixin implements UnifiedSearchTrees {
    @Unique
    private final SearchHosts qolUnified$hosts = new SearchHosts();

    @Override
    public SearchHosts qolUnified$searchHosts() {
        return qolUnified$hosts;
    }

    @Inject(method = "updateCreativeTooltips", at = @At("HEAD"))
    private void qolUnified$creativeChanged(HolderLookup.Provider registries, List<ItemStack> items,
            CallbackInfo ci) {
        qolUnified$hosts.creativeChanged(items);
    }

    @Inject(method = "updateRecipes", at = @At("HEAD"))
    private void qolUnified$recipesChanged(ClientRecipeBook recipeBook, RegistryAccess.Frozen registries,
            CallbackInfo ci) {
        qolUnified$hosts.recipesChanged(recipeBook.getCollections(), Minecraft.getInstance().level);
    }
}
