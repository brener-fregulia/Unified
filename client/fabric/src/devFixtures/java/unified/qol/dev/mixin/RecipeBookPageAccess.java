package unified.qol.dev.mixin;

import java.util.List;
import net.minecraft.client.gui.screens.recipebook.RecipeBookPage;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Development-only (Unified Search game test): the collections the recipe book shows, in its order. */
@Mixin(RecipeBookPage.class)
public interface RecipeBookPageAccess {
    @Accessor("recipeCollections")
    List<RecipeCollection> qolDev$collections();
}
