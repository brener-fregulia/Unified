package unified.qol.core.era;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A screen that draws something under the blur of its background (version adapter). */
public abstract class BackdropScreen extends Screen {
    protected BackdropScreen(Component title) {
        super(title);
    }

    protected abstract void beforeBlur(GuiGraphicsExtractor graphics);

    @Override
    public void extractBlurredBackground(GuiGraphicsExtractor graphics) {
        beforeBlur(graphics);
        super.extractBlurredBackground(graphics);
    }
}
