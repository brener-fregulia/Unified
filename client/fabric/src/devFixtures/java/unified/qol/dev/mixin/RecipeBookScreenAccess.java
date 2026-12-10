package unified.qol.dev.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Development-only (Unified Search game test): the screen's recipe book. */
@Mixin(AbstractRecipeBookScreen.class)
public interface RecipeBookScreenAccess {
    @Accessor("recipeBookComponent")
    RecipeBookComponent<?> qolDev$recipeBook();
}
