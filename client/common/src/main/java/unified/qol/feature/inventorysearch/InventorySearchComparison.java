package unified.qol.feature.inventorysearch;

import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import unified.qol.core.era.EraGui;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import unified.qol.ui.FeatureComparisons;

/**
 * The settings comparison for Inventory Search (settings-ux-v1.md §8; FR1): four fixed slots searched for "diamond":
 * a diamond and a diamond pickaxe (direct matches), a shulker box holding diamonds (a nested match at depth 1 while
 * "Search inside containers" is on, otherwise dimmed) and stone (dimmed). The marks are drawn by the search's own
 * code; the samples are built in memory and nothing is searched.
 */
public final class InventorySearchComparison implements FeatureComparisons.Comparison {
    private static final Identifier SLOT = Identifier.withDefaultNamespace("container/slot");
    private static final int SLOT_SIZE = 18;
    private static final int GAP = 4;
    private static final int COUNT = 4;

    private List<ItemStack> stacks;

    public static void register() {
        FeatureComparisons.register(InventorySearchSettings.ID, new InventorySearchComparison());
    }

    private InventorySearchComparison() {
    }

    @Override
    public boolean available() {
        return FeatureComparisons.itemsAvailable();
    }

    @Override
    public int width() {
        return 128;
    }

    @Override
    public int height() {
        return SLOT_SIZE + 12;
    }

    @Override
    public void draw(GuiGraphicsExtractor g, Font font, int x, int y, boolean qol) {
        if (stacks == null) {
            ItemStack box = new ItemStack(Items.SHULKER_BOX);
            box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND, 9))));
            stacks = List.of(new ItemStack(Items.DIAMOND, 12), new ItemStack(Items.DIAMOND_PICKAXE), box,
                    new ItemStack(Items.STONE, 64));
        }
        boolean nested = !InventorySearchFeature.isActive() || InventorySearchFeature.searchInsideContainers();
        if (qol) {
            g.text(font, net.minecraft.network.chat.Component.translatable("qol_unified.inventory_search.total",
                    nested ? 22 : 13), x, y + SLOT_SIZE + 2, 0xFFFFFFFF);
        }
        int sx = x;
        for (int i = 0; i < COUNT; i++) {
            ItemStack stack = stacks.get(i);
            EraGui.sprite(g, SLOT, sx, y, SLOT_SIZE, SLOT_SIZE);
            g.item(stack, sx + 1, y + 1);
            if (i != 2) {
                // Stack counts only: the box would pick up Shulker Preview's live slot overlay, also on the vanilla side.
                g.itemDecorations(font, stack, sx + 1, y + 1);
            }
            if (qol) {
                switch (i) {
                    case 0, 1 -> InventorySearchSession.mark(g, font, sx + 1, y + 1, false, true, 0);
                    case 2 -> InventorySearchSession.mark(g, font, sx + 1, y + 1, !nested, false, 1);
                    default -> InventorySearchSession.mark(g, font, sx + 1, y + 1, true, false, 0);
                }
            }
            sx += SLOT_SIZE + GAP;
        }
    }
}
