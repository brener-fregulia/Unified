package unified.server.common;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.BrewingStandBlock;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import unified.protocol.capability.BlockProgress;
import unified.protocol.server.Extracted;
import unified.server.common.era.EraSaves;

/**
 * {@code unified:block_progress} (TI-B1) on vanilla servers: Fabric dedicated and the integrated host. Read-only, server
 * thread only, from an already validated loaded block entity. The furnace and brewing counters are private fields
 * without getters, so they are read from the block entity's own save output ({@code saveCustomOnly}: an in-memory
 * tag, no disk, no Mixin); its item list is discarded unread. The lectern's page count comes from the book's
 * component page list size; no page text is read or sent.
 */
final class BlockProgressProvider {
    private BlockProgressProvider() {
    }

    static boolean eligible(BlockState state, BlockEntity be) {
        return state.getBlock() instanceof AbstractFurnaceBlock && be instanceof AbstractFurnaceBlockEntity
                || state.getBlock() instanceof BrewingStandBlock && be instanceof BrewingStandBlockEntity
                || state.getBlock() instanceof BeehiveBlock && be instanceof BeehiveBlockEntity
                || state.getBlock() instanceof ComparatorBlock && be instanceof ComparatorBlockEntity
                || state.getBlock() instanceof LecternBlock && be instanceof LecternBlockEntity;
    }

    static Extracted read(ServerLevel level, BlockEntity be) {
        BlockProgress progress = progress(level, be);
        return progress == null ? null : new Extracted(progress.revision(), progress.encode());
    }

    static BlockProgress progress(ServerLevel level, BlockEntity be) {
        long now = level.getGameTime();
        boolean frozen = level.tickRateManager().isFrozen() && !level.tickRateManager().isSteppingForward();
        return switch (be) {
            case AbstractFurnaceBlockEntity furnace -> {
                CompoundTag t = furnace.saveCustomOnly(level.registryAccess());
                yield BlockProgress.furnace(now, frozen, stalled(level, furnace), EraSaves.intOr(t, "lit_time_remaining", 0),
                        EraSaves.intOr(t, "lit_total_time", 0), EraSaves.intOr(t, "cooking_time_spent", 0),
                        EraSaves.intOr(t, "cooking_total_time", 0));
            }
            case BrewingStandBlockEntity stand -> {
                CompoundTag t = stand.saveCustomOnly(level.registryAccess());
                yield BlockProgress.brewing(now, frozen, EraSaves.intOr(t, "Fuel", 0), EraSaves.intOr(t, "BrewTime", 0),
                        EraSaves.intOr(t, "total_brew_time", unified.server.common.era.Brewing.UNSAVED_TOTAL));
            }
            case BeehiveBlockEntity hive -> new BlockProgress.Hive(Math.min(BeehiveBlockEntity.MAX_OCCUPANTS,
                    hive.getOccupantCount()), BeehiveBlockEntity.MAX_OCCUPANTS);
            case ComparatorBlockEntity comparator ->
                    new BlockProgress.Comparator(Math.clamp(comparator.getOutputSignal(), 0, 15));
            case LecternBlockEntity lectern -> lectern(lectern);
            default -> null;
        };
    }

    /**
     * Vanilla's own {@code canBurn} condition, server-side only (TI-E1 stage 1): no cooking recipe of this furnace's
     * type for the input, or a result slot that cannot take the result. Nothing of the items is sent.
     */
    static boolean stalled(ServerLevel level, AbstractFurnaceBlockEntity furnace) {
        ItemStack input = furnace.getItem(0);
        if (input.isEmpty()) {
            return false;
        }
        net.minecraft.world.item.crafting.RecipeType<? extends net.minecraft.world.item.crafting.AbstractCookingRecipe>
                type = furnace instanceof net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity
                        ? net.minecraft.world.item.crafting.RecipeType.BLASTING
                        : furnace instanceof net.minecraft.world.level.block.entity.SmokerBlockEntity
                                ? net.minecraft.world.item.crafting.RecipeType.SMOKING
                                : net.minecraft.world.item.crafting.RecipeType.SMELTING;
        net.minecraft.world.item.crafting.SingleRecipeInput recipeInput =
                new net.minecraft.world.item.crafting.SingleRecipeInput(input);
        var recipe = level.recipeAccess().getRecipeFor(type, recipeInput, level);
        if (recipe.isEmpty()) {
            return true;
        }
        ItemStack result = unified.server.common.era.Cooking.result(recipe.get().value(), recipeInput, level);
        ItemStack output = furnace.getItem(2);
        if (result.isEmpty() || output.isEmpty()) {
            return result.isEmpty();
        }
        return !ItemStack.isSameItemSameComponents(output, result)
                || output.getCount() + result.getCount() > Math.min(furnace.getMaxStackSize(), output.getMaxStackSize());
    }

    private static BlockProgress lectern(LecternBlockEntity lectern) {
        if (!lectern.hasBook()) {
            return new BlockProgress.Lectern(0, 0);
        }
        ItemStack book = lectern.getBook();
        WrittenBookContent written = book.get(DataComponents.WRITTEN_BOOK_CONTENT);
        WritableBookContent writable = book.get(DataComponents.WRITABLE_BOOK_CONTENT);
        int pages = Math.max(1, written != null ? written.pages().size() : writable != null ? writable.pages().size() : 0);
        return new BlockProgress.Lectern(Math.clamp(lectern.getPage(), 0, pages - 1), pages);
    }
}
