package unified.client.neoforge.mixin;

import java.util.List;
import net.minecraft.client.multiplayer.SessionSearchTrees;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.qol.feature.unifiedsearch.UnifiedSearchTrees;

/**
 * NeoForge builds the search tree of every creative tab through its own overload, so vanilla's method, which the shared
 * {@code SessionSearchTreesMixin} watches, is not called. Only the main search tab's items are Unified Search's.
 */
@Mixin(SessionSearchTrees.class)
abstract class SearchTreesMixin {
    @Inject(method = "updateCreativeTooltips(Lnet/minecraft/core/HolderLookup$Provider;Ljava/util/List;"
            + "Lnet/minecraft/client/multiplayer/SessionSearchTrees$Key;)V", at = @At("HEAD"))
    private void unifiedClient$creativeChanged(HolderLookup.Provider registries, List<ItemStack> items,
            SessionSearchTrees.Key key, CallbackInfo ci) {
        if (key == SessionSearchTrees.CREATIVE_NAMES) {
            ((UnifiedSearchTrees) this).qolUnified$searchHosts().creativeChanged(items);
        }
    }
}
