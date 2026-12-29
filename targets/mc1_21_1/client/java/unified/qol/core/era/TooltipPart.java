package unified.qol.core.era;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

/**
 * A part of a tooltip that Unified draws, in the form vanilla has since 1.21.2. 1.21.1 asks for the height without the
 * font and does not say how large the tooltip is: the part gets its own size.
 */
public interface TooltipPart extends ClientTooltipComponent {
    int getHeight(Font font);

    void renderImage(Font font, int x, int y, int width, int height, GuiGraphics graphics);

    @Override
    default int getHeight() {
        return getHeight(Minecraft.getInstance().font);
    }

    @Override
    default void renderImage(Font font, int x, int y, GuiGraphics graphics) {
        renderImage(font, x, y, getWidth(font), getHeight(font), graphics);
    }
}
