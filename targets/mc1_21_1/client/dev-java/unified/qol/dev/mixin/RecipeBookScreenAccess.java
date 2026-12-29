package unified.qol.dev.mixin;

import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Development-only: 1.21.1 has no common screen with a recipe book; {@code RecipeBooks} asks the screen itself. */
@Mixin(InventoryScreen.class)
public interface RecipeBookScreenAccess {
    @Accessor("recipeBookComponent")
    RecipeBookComponent qolDev$recipeBook();
}
