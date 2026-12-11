package unified.qol.feature.armorhud;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import unified.qol.core.SettingsSnapshot;
import unified.qol.ui.FeatureComparisons;

/**
 * The settings comparison for Armor HUD (settings-ux-v1.md §8; FR1): the offhand slot holding a shield, alone
 * (vanilla) and with the armor strip beside it: an undamaged helmet, a half-worn chestplate, nearly broken leggings
 * and undamaged boots, with numbers when "Show numeric durability" is on. Follows every setting (FR1.1): slot
 * backgrounds, numbers above or below and their size. Drawn by the Armor HUD's own renderer from stacks built in
 * memory; no player is read.
 */
public final class ArmorHudComparison implements FeatureComparisons.Comparison {
    private static final Identifier OFFHAND = Identifier.withDefaultNamespace("hud/hotbar_offhand_left");
    private static final int OFFHAND_WIDTH = 29;
    private static final int OFFHAND_HEIGHT = 24;
    /** Room above and below the strip for the numbers (the largest, 100 %). */
    private static final int NUMBERS = 10;

    private ItemStack[] armor;
    private ItemStack shield;

    public static void register() {
        FeatureComparisons.register(ArmorHudSettings.ID, new ArmorHudComparison());
    }

    private ArmorHudComparison() {
    }

    @Override
    public boolean available() {
        return FeatureComparisons.itemsAvailable();
    }

    @Override
    public int width() {
        return ArmorHudLayout.WIDTH + ArmorHudLayout.GAP + OFFHAND_WIDTH;
    }

    @Override
    public int height() {
        return NUMBERS + OFFHAND_HEIGHT + NUMBERS;
    }

    @Override
    public void draw(GuiGraphicsExtractor g, Font font, int x, int y, boolean qol) {
        if (armor == null) {
            armor = new ItemStack[] {new ItemStack(Items.NETHERITE_HELMET), damaged(Items.DIAMOND_CHESTPLATE, 264),
                    damaged(Items.IRON_LEGGINGS, 220), new ItemStack(Items.LEATHER_BOOTS)};
            shield = new ItemStack(Items.SHIELD);
        }
        // As on the HUD: the offhand sprite one pixel above the hotbar-height strip.
        int offhandX = x + ArmorHudLayout.WIDTH + ArmorHudLayout.GAP;
        int top = y + NUMBERS;
        g.blitSprite(RenderPipelines.GUI_TEXTURED, OFFHAND, offhandX, top, OFFHAND_WIDTH, OFFHAND_HEIGHT);
        g.item(shield, offhandX + 3, top + 4);
        if (qol) {
            SettingsSnapshot settings = ArmorHudFeature.activeSettings();
            ArmorHudLayout.Style style = settings != null ? ArmorHudRenderer.style(settings)
                    : new ArmorHudLayout.Style(false, false, false, 0.75f);
            ArmorHudRenderer.draw(g, font, null, armor, new ArmorHudLayout.Origin(x, top + 1), style);
        }
    }

    private static ItemStack damaged(Item item, int damage) {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.DAMAGE, damage);
        return stack;
    }
}
