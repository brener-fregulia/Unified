package unified.qol.core.era;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A screen that draws something under the blur of its background (1.21.5: the blur takes what is already drawn). */
public abstract class BackdropScreen extends Screen {
    protected BackdropScreen(Component title) {
        super(title);
    }

    protected abstract void beforeBlur(GuiGraphics graphics);

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        beforeBlur(graphics);
        graphics.flush();
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
    }
}
