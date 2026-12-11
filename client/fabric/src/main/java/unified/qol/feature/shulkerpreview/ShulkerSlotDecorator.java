package unified.qol.feature.shulkerpreview;

import unified.qol.core.SettingsSnapshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.ItemStack;

/**
 * Mixin SP-1 (shulker-preview-v1.md §6.1, §6.1a, §15): after vanilla's slot decorations, draws the content icon
 * (first occupied slot or predominant item, per {@code slot_icon_source}) at half size in the top-right quadrant
 * and two bundle-style capacity bars on the item-bar rows: item capacity, then occupied slots (SP1.1). Nothing is drawn for other items, empty or unknown boxes, or
 * while the feature or setting is off.
 */
public final class ShulkerSlotDecorator {
    /** Public: Target Info draws the same bars for an authoritative placed-box summary (SC8). The bundle's bar colors in Minecraft 26.3 ({@code BundleItem.BAR_COLOR}, {@code FULL_BAR_COLOR}). */
    public static final int BAR = ARGB.colorFromFloat(1.0f, 0.44f, 0.53f, 1.0f);
    public static final int BAR_FULL = ARGB.colorFromFloat(1.0f, 1.0f, 0.33f, 0.33f);
    /** Slot occupancy (SP1, SP1.1): the tooltip previews' turquoise. */
    public static final int SLOT_BAR = 0xFF2FD6C8;

    private static long decorated;

    private ShulkerSlotDecorator() {
    }

    public static void decorate(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
        SettingsSnapshot settings = ShulkerPreviewFeature.activeSettings();
        if (settings == null || !settings.getBoolean(ShulkerPreviewSettings.SLOT_ICON)
                || !ShulkerContents.isShulkerBox(stack)) {
            return;
        }
        ShulkerSummary<ItemStack> summary = ShulkerContents.summary(stack);
        if (summary == null) {
            return;
        }
        draw(g, stack, summary, settings.getEnum(ShulkerPreviewSettings.SLOT_ICON_SOURCE), x, y);
        decorated++;
    }

    /** Draws the icon and bar for a known summary; also used by the settings comparison. */
    static void draw(GuiGraphicsExtractor g, ItemStack stack, ShulkerSummary<ItemStack> summary, String source,
            int x, int y) {
        // Content icon (first occupied slot or predominant kind): 8×8 in the top-right quadrant, glint kept, no count.
        ItemStack icon = summary.iconStack(source);
        if (icon != null) {
            g.pose().pushMatrix();
            g.pose().translate(x + 8, y);
            g.pose().scale(0.5f, 0.5f);
            g.item(icon, 0, 0);
            g.pose().popMatrix();
        }
        // Capacity bars in vanilla's item-bar footprint (rows 13–14, columns 2–14); never over an existing bar (e.g.
        // durability). Row 13: item capacity, as before; row 14 (SP1.1): occupied slots, in turquoise, where vanilla
        // leaves its bar's black shadow. Row 15 stays free for Inventory Search's frames.
        if (!stack.isBarVisible()) {
            int bx = x + 2;
            int by = y + 13;
            g.fill(RenderPipelines.GUI, bx, by, bx + ShulkerSummary.BAR_WIDTH, by + 2, 0xFF000000);
            g.fill(RenderPipelines.GUI, bx, by, bx + summary.barWidth(), by + 1, summary.full() ? BAR_FULL : BAR);
            g.fill(RenderPipelines.GUI, bx, by + 1, bx + summary.slotBarWidth(), by + 2, SLOT_BAR);
        }
    }

    /** Slots decorated so far; for development game tests. */
    public static long decorated() {
        return decorated;
    }
}
