package unified.qol.feature.inventorytabs;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.DyeColor;
import unified.qol.core.era.EraClient;
import unified.qol.ui.FeatureComparisons;

/**
 * The settings comparison for Inventory Tabs (settings-ux-v1.md §8, inventory-tabs-v1.md SA3.1): a schematic chest
 * screen, drawn with fills, without tabs (vanilla) and with its tab row above it: the open chest first, selected and
 * joined to the container, then the Shulker Boxes stored in it. It is an illustration, not a live inventory: nothing
 * is read from the world or the player. Item icons appear once a world is loaded; before that each tab shows a plain
 * colored mark.
 */
public final class InventoryTabsComparison implements FeatureComparisons.Comparison {
    private static final int TAB = 18;
    private static final int STEP = TAB + 2;
    private static final int COLUMNS = 9;
    private static final int SLOT = 10;
    private static final int PAD = 4;
    private static final int TITLE = 9;
    private static final int CONTAINER_W = COLUMNS * SLOT + 2 * PAD;
    private static final int CONTAINER_H = TITLE + 3 * SLOT + 2 * PAD;
    private static final int SELECTED = 0;
    private static final int[] MARKS = {0xFFA0723A, 0xFF7E4A8C, 0xFFB03A2E, 0xFF3A6EA5, 0xFF5E8C31};
    private static final int FACE = 0xFFC6C6C6;
    private static final int FACE_IDLE = 0xFF8B8B8B;

    private ItemStack[] icons;

    public static void register() {
        FeatureComparisons.register(InventoryTabsSettings.ID, new InventoryTabsComparison());
    }

    private InventoryTabsComparison() {
    }

    @Override
    public int width() {
        return CONTAINER_W;
    }

    @Override
    public int height() {
        return TAB + CONTAINER_H;
    }

    @Override
    public void draw(GuiGraphicsExtractor g, Font font, int x, int y, boolean qol) {
        int top = y + TAB;
        container(g, x, top);
        if (!qol) {
            return;
        }
        if (icons == null && FeatureComparisons.itemsAvailable()) {
            icons = new ItemStack[] {new ItemStack(Items.CHEST), new ItemStack(Items.SHULKER_BOX),
                    new ItemStack(EraClient.shulkerBox(DyeColor.RED)), new ItemStack(EraClient.shulkerBox(DyeColor.BLUE)),
                    new ItemStack(EraClient.shulkerBox(DyeColor.LIME))};
        }
        for (int i = 0; i < MARKS.length; i++) {
            int tx = x + i * STEP;
            boolean selected = i == SELECTED;
            g.fill(tx, y, tx + TAB, y + TAB, 0xFF000000);
            g.fill(tx + 1, y + 1, tx + TAB - 1, y + TAB - 1, selected ? FACE : FACE_IDLE);
            g.fill(tx + 1, y + 1, tx + TAB - 1, y + 2, 0xFFFFFFFF);
            g.fill(tx + 1, y + 1, tx + 2, y + TAB - 1, 0xFFFFFFFF);
            if (selected) {
                // Joined to the container, as the open parent's tab is in game.
                g.fill(tx + 1, y + TAB - 2, tx + TAB - 1, top + 2, FACE);
            }
            if (icons != null) {
                g.item(icons[i], tx + 1, y + 1);
            } else {
                g.fill(tx + 5, y + 5, tx + TAB - 5, y + TAB - 5, MARKS[i]);
            }
        }
    }

    /** A chest screen in miniature: frame, title line and three rows of slots. */
    private static void container(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x, y, x + CONTAINER_W, y + CONTAINER_H, 0xFF000000);
        g.fill(x + 1, y + 1, x + CONTAINER_W - 1, y + CONTAINER_H - 1, FACE);
        g.fill(x + 1, y + 1, x + CONTAINER_W - 1, y + 2, 0xFFFFFFFF);
        g.fill(x + 1, y + CONTAINER_H - 2, x + CONTAINER_W - 1, y + CONTAINER_H - 1, 0xFF555555);
        g.fill(x + PAD, y + PAD, x + PAD + 30, y + PAD + 3, 0xFF404040);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < COLUMNS; col++) {
                int sx = x + PAD + col * SLOT;
                int sy = y + PAD + TITLE + row * SLOT;
                g.fill(sx, sy, sx + SLOT - 1, sy + SLOT - 1, 0xFF373737);
                g.fill(sx + 1, sy + 1, sx + SLOT - 1, sy + SLOT - 1, 0xFF8B8B8B);
            }
        }
    }
}
