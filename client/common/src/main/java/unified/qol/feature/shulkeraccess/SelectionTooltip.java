package unified.qol.feature.shulkeraccess;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import unified.qol.core.item.ShulkerSelection;

/** Single selected stack when Shulker Preview is off (Q-SA20). */
record SelectionTooltip(ShulkerSelection.Indicator selection) implements ClientTooltipComponent {
    private Component label() {
        return Component.translatable("qol_unified.shulker_access.selected",
                selection.item().getCount(), selection.item().getHoverName());
    }

    @Override
    public int getWidth(Font font) {
        return 20 + font.width(label());
    }

    @Override
    public int getHeight(Font font) {
        return 19;
    }

    @Override
    public void extractImage(Font font, int x, int y, int width, int height, GuiGraphicsExtractor graphics) {
        graphics.item(selection.item(), x, y);
        graphics.text(font, label(), x + 20, y + 4, 0xFFFFFFFF, true);
        ShulkerSelection.displayed(selection.box(), selection.index());
    }
}
