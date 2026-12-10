package unified.qol.core.item;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import org.jspecify.annotations.Nullable;

/**
 * What the client knows about the items inside a container item, read only from the stack's own data components
 * (shared by Shulker Preview and Inventory Search; feature-neutral). Nothing is requested from the server and nothing
 * is changed. Contents count as unknown, never guessed, when the component is missing, when a shulker box still has
 * an unopened loot table, or when the item's own tooltip display hides the component (as vanilla's tooltip does).
 */
public final class ClientItemContents {
    private ClientItemContents() {
    }

    public static boolean isShulkerBox(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof BlockItem item
                && item.getBlock() instanceof ShulkerBoxBlock;
    }

    /** A shulker box's known, non-empty {@code minecraft:container} component, or null. */
    public static @Nullable ItemContainerContents shulkerBox(ItemStack stack) {
        if (!isShulkerBox(stack) || stack.has(DataComponents.CONTAINER_LOOT)) {
            return null;
        }
        ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
        if (contents == null || contents == ItemContainerContents.EMPTY || !shows(stack, DataComponents.CONTAINER)) {
            return null;
        }
        return contents;
    }

    /** A bundle's known, non-empty {@code minecraft:bundle_contents} component (every bundle color), or null. */
    public static @Nullable BundleContents bundle(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        BundleContents contents = stack.get(DataComponents.BUNDLE_CONTENTS);
        if (contents == null || contents.isEmpty() || !shows(stack, DataComponents.BUNDLE_CONTENTS)) {
            return null;
        }
        return contents;
    }

    /**
     * The non-empty items directly inside a shulker box or a bundle, as fresh copies in slot order; empty for any other
     * item or unknown contents. May throw for a malformed component; callers decide how to degrade.
     */
    public static List<ItemStack> children(ItemStack stack) {
        ItemContainerContents box = shulkerBox(stack);
        if (box != null) {
            return box.nonEmptyItemCopyStream().toList();
        }
        BundleContents bundle = bundle(stack);
        if (bundle != null) {
            return bundle.itemCopies().filter(s -> !s.isEmpty()).toList();
        }
        return List.of();
    }

    private static boolean shows(ItemStack stack, net.minecraft.core.component.DataComponentType<?> type) {
        return stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT).shows(type);
    }
}
