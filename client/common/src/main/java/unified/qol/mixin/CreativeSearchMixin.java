package unified.qol.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.searchtree.SearchTree;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import unified.qol.feature.unifiedsearch.CreativeSearchAdapter;

/**
 * Unified Search in the creative inventory (unified-search-v1.md §4.1; Q-USR10 [Approved 2026-12-10]): wraps the one
 * {@code SearchTree.search} call of {@code refreshSearchResults}. Vanilla's search always runs first with the same
 * arguments; its result is extended, never replaced or reordered. {@code @WrapOperation} chains with other mods
 * wrapping the same call.
 */
@Mixin(CreativeModeInventoryScreen.class)
abstract class CreativeSearchMixin {
    @Shadow
    private EditBox searchBox;
    @Shadow
    private static CreativeModeTab selectedTab;

    @WrapOperation(method = "refreshSearchResults", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/searchtree/SearchTree;search(Ljava/lang/String;)Ljava/util/List;"))
    private List<ItemStack> qolUnified$unifiedSearch(SearchTree<ItemStack> tree, String query,
            Operation<List<ItemStack>> original) {
        List<ItemStack> vanilla = original.call(tree, query);
        if (selectedTab.getType() != CreativeModeTab.Type.SEARCH) {
            return vanilla; // NeoForge: a mod's own tab with a search bar, over that tab's items only
        }
        // The connection vanilla has just taken this tree from. (No @Local: 1.21.11 has no local variable table.)
        var searchTrees = Minecraft.getInstance().getConnection().searchTrees();
        return CreativeSearchAdapter.results(searchTrees, searchBox.getValue(), vanilla);
    }
}
