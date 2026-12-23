package unified.qol.feature.shulkerpreview;

import unified.qol.feature.shulkerpreview.ShulkerSummary.Kind;
import unified.qol.feature.shulkerpreview.ShulkerSummary.Slot;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import unified.qol.core.era.EraGui;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.ItemStack;

/**
 * Draws the shulker preview inside the vanilla tooltip (shulker-preview-v1.md §6.2, §6.3). The compact layout lists
 * the predominant kind, the other kinds, a summary line and the two capacity bars (SP1); the full layout is the exact
 * 9×3 grid and the same bars. The box's dye
 * color is a thin accent line; everything else uses vanilla sprites, item rendering and text.
 */
public final class ShulkerTooltipComponent implements ClientTooltipComponent {
    private static final Identifier SLOT = Identifier.withDefaultNamespace("container/slot");
    private static final int SLOT_SIZE = 18;
    private static final int ROW = 18;
    /** Spacing of the compact "other kinds" row: a little wider than a slot so counts do not touch. */
    private static final int KIND_STEP = 20;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int DIM = 0xFFAAAAAA;
    private static final int HINT = 0xFF707070;
    /** SP1: the two capacity bars, each {@link #BAR_HEIGHT} px on a black track, 1 px apart. */
    static final int BAR_HEIGHT = 2;
    static final int BARS_HEIGHT = 2 * BAR_HEIGHT + 1;
    private static final int TRACK = 0xFF000000;
    /** Slot occupancy: turquoise, distinct from the item-capacity bar's bundle blue and red. */
    static final int SLOT_BAR = ShulkerSlotDecorator.SLOT_BAR;

    private final ShulkerTooltip data;

    public ShulkerTooltipComponent(ShulkerTooltip data) {
        this.data = data;
    }

    private ShulkerSummary<ItemStack> summary() {
        return data.summary();
    }

    // ---- Measuring ----

    @Override
    public int getHeight(Font font) {
        if (data.full()) {
            return 3 + 3 * SLOT_SIZE + 2 + BARS_HEIGHT + 2 + (data.search() == null ? 0 : 11);
        }
        int height = 3 + ROW + 2; // accent + predominant row
        if (!summary().listedOthers().isEmpty()) {
            height += ROW + 1;
        }
        height += 10; // summary line
        height += BARS_HEIGHT + 1;
        if (data.shiftHint()) {
            height += 10;
        }
        return height + 2;
    }

    @Override
    public int getWidth(Font font) {
        if (data.full()) {
            return data.search() == null ? 9 * SLOT_SIZE : Math.max(9 * SLOT_SIZE, font.width(data.search().label()));
        }
        Kind<ItemStack> main = summary().predominant();
        int width = 20 + Math.max(font.width(kindName(main)), font.width(itemsText(main.total())));
        int others = summary().listedOthers().size() * KIND_STEP;
        if (summary().hiddenKinds() > 0) {
            others += 2 + font.width(moreText());
        }
        width = Math.max(width, others);
        width = Math.max(width, font.width(summaryText()));
        if (data.shiftHint()) {
            width = Math.max(width, font.width(shiftHint()));
        }
        return width;
    }

    // ---- Drawing ----

    @Override
    public void extractImage(Font font, int x, int y, int width, int height, GuiGraphicsExtractor g) {
        // Subtle accent in the box's color (Q-SP5).
        g.fill(x, y + 1, x + getWidth(font), y + 2, ARGB.color(0xB0, data.accent()));
        int top = y + 3;
        if (data.full()) {
            full(g, font, x, top);
            int barY = top + 3 * SLOT_SIZE + 2;
            bars(g, x, barY, 9 * SLOT_SIZE);
            if (data.search() != null) {
                g.text(font, data.search().label(), x, barY + BARS_HEIGHT + 2, TEXT, true);
            }
        } else {
            compact(g, font, x, top, getWidth(font));
        }
    }

    /**
     * SP1: item capacity (Σ count ÷ each stack's own max stack size ÷ 27, the slot overlay's bar and colors) and,
     * right below it, occupied slots ÷ 27 in turquoise. Both use the bundle's bar rule at the preview's width.
     */
    private void bars(GuiGraphicsExtractor g, int x, int y, int width) {
        ShulkerSummary<ItemStack> s = summary();
        bar(g, x, y, width, s.fraction(), s.full() ? ShulkerSlotDecorator.BAR_FULL : ShulkerSlotDecorator.BAR);
        bar(g, x, y + BAR_HEIGHT + 1, width, s.slotFraction(), SLOT_BAR);
    }

    private static void bar(GuiGraphicsExtractor g, int x, int y, int width, double fraction, int color) {
        g.fill(x, y, x + width, y + BAR_HEIGHT, TRACK);
        int filled = ShulkerSummary.barWidth(fraction, width);
        if (filled > 0) {
            g.fill(x, y, x + filled, y + BAR_HEIGHT, color);
        }
    }

    private void compact(GuiGraphicsExtractor g, Font font, int x, int y, int width) {
        Kind<ItemStack> main = summary().predominant();
        g.item(main.representative(), x, y + 1);
        g.text(font, kindName(main), x + 20, y, TEXT, true);
        g.text(font, itemsText(main.total()), x + 20, y + 9, DIM, true);
        y += ROW + 2;
        List<Kind<ItemStack>> others = summary().listedOthers();
        if (!others.isEmpty()) {
            int ox = x;
            for (Kind<ItemStack> kind : others) {
                g.item(kind.representative(), ox, y);
                g.itemDecorations(font, kind.representative(), ox, y, ShulkerSummary.shortCount(kind.total()));
                ox += KIND_STEP;
            }
            if (summary().hiddenKinds() > 0) {
                g.text(font, moreText(), ox + 2, y + 5, DIM, true);
            }
            y += ROW + 1;
        }
        g.text(font, summaryText(), x, y, DIM, true);
        y += 10;
        bars(g, x, y, width);
        y += BARS_HEIGHT + 1;
        if (data.shiftHint()) {
            g.text(font, shiftHint(), x, y, HINT, true);
        }
    }

    private void full(GuiGraphicsExtractor g, Font font, int x, int y) {
        List<Slot<ItemStack>> slots = summary().slots();
        int ordinal = 0;
        for (int i = 0; i < ShulkerSummary.SLOTS; i++) {
            int sx = x + (i % 9) * SLOT_SIZE;
            int sy = y + (i / 9) * SLOT_SIZE;
            EraGui.sprite(g, SLOT, sx, sy, SLOT_SIZE, SLOT_SIZE);
            Slot<ItemStack> slot = slots.get(i);
            if (!slot.empty()) {
                // The original stack, as a container draws it: count, durability bar and glint.
                g.item(slot.stack(), sx + 1, sy + 1);
                if (data.search() != null) data.search().draw(g, font, ordinal++, sx + 1, sy + 1);
                g.itemDecorations(font, slot.stack(), sx + 1, sy + 1);
            }
            if (i == data.selected()) {
                unified.qol.core.item.ShulkerSelection.displayed(data.source(), i);
                // Shulker Access quick-access selection: the bundle's convention, a light fill and a white frame.
                g.fill(sx + 1, sy + 1, sx + SLOT_SIZE - 1, sy + SLOT_SIZE - 1, 0x60FFFFFF);
                g.outline(sx, sy, SLOT_SIZE, SLOT_SIZE, 0xFFFFFFFF);
            }
        }
    }

    // ---- Texts ----

    private static Component kindName(Kind<ItemStack> kind) {
        // Grouping ignores components, so the kind is named after the item, not a stack's custom name.
        return kind.representative().getItem().getName(kind.representative().getItem().getDefaultInstance());
    }

    /** "Shift: full view" with the key in gold and the rest in the muted hint color (shulker-preview-v1.md §15). */
    static Component shiftHint() {
        return ShulkerHint.text();
    }

    private static Component itemsText(long total) {
        return Component.translatable(ShulkerPreviewTexts.ITEMS, total);
    }

    private Component moreText() {
        return Component.translatable(ShulkerPreviewTexts.MORE_KINDS, summary().hiddenKinds());
    }

    private Component summaryText() {
        return Component.translatable(ShulkerPreviewTexts.SUMMARY, summary().usedSlots(), ShulkerSummary.SLOTS,
                summary().totalItems(), summary().kinds().size());
    }
}
