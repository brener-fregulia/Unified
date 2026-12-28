package unified.qol.feature.inventorysearch;

import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import unified.qol.core.era.EraTooltip;

/**
 * Vanilla's text field with the match count drawn inside its right end (inventory-search-v1.md §5). The text area is
 * narrowed by the count's width, so typed text never runs under it.
 */
final class InventorySearchBox extends EditBox {
    private static final int COUNT_COLOR = 0xFFA0A0A0;
    private static final int NO_MATCH_COLOR = 0xFFE07070;

    private final Font font;
    private String countText = "";
    private List<Component> breakdown = List.of();
    private SlotMatches displayed;
    private int measuredWidth;
    private int countColor = COUNT_COLOR;

    InventorySearchBox(Font font, Component narration) {
        super(font, 0, 0, SearchFieldLayout.MAX_WIDTH, SearchFieldLayout.HEIGHT, narration);
        this.font = font;
        setMaxLength(50);
        setHint(Component.translatable(InventorySearchTexts.HINT));
    }

    void setCount(SlotMatches matches, SearchQuantities numbers) {
        if (matches == displayed && measuredWidth == getWidth()) return;
        measuredWidth = getWidth();
        displayed = matches;
        var totals = matches.totals();
        String exact = numbers.format(totals.units(), totals.partial());
        countText = matches.active() ? exact : "";
        if (font.width(countText) > getWidth() - 24) {
            countText = numbers.compact(totals.units(), totals.partial());
            if (font.width(countText) > getWidth() - 19) {
                countText = font.plainSubstrByWidth(countText, getWidth() - 26) + "…";
            }
        }
        breakdown = matches.active() ? numbers.breakdown(totals) : List.of();
        countColor = totals.units() == 0 && !totals.partial() ? NO_MATCH_COLOR : COUNT_COLOR;
        setMessage(matches.active() ? Component.translatable(InventorySearchTexts.NARRATION_COUNT, exact)
                : Component.translatable(InventorySearchTexts.NARRATION));
    }

    @Override
    public int getInnerWidth() {
        // EditBox's constructor calls this before the fields below are set.
        int count = countText == null || countText.isEmpty() ? 0 : font.width(countText) + 3;
        return Math.max(8, super.getInnerWidth() - count);
    }

    @Override
    public void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractWidgetRenderState(graphics, mouseX, mouseY, a);
        if (isVisible() && !countText.isEmpty()) {
            int x = getX() + getWidth() - 4 - font.width(countText);
            int y = getY() + (getHeight() - 8) / 2;
            graphics.text(font, countText, x, y, countColor);
            if (mouseX >= x - 2 && isMouseOver(mouseX, mouseY)) {
                EraTooltip.set(graphics, font, breakdown, Optional.empty(), mouseX, mouseY);
            }
        }
    }
}
