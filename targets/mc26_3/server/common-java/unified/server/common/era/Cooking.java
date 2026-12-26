package unified.server.common.era;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;

/** What a furnace recipe makes (version adapter). */
public final class Cooking {
    private Cooking() {}

    public static ItemStack result(AbstractCookingRecipe recipe, SingleRecipeInput input, ServerLevel level) {
        return recipe.assemble(input);
    }
}
