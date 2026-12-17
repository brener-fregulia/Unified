package unified.qol.feature.inventorysort;

import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

/**
 * A compact Inventory Sort control (SA3.2): a 10 px icon button drawn with fills (no texture), placed inside the
 * container's label rows instead of a row of large buttons above the container. The tooltip names the action.
 */
final class SortIcon extends AbstractButton {
    static final int SIZE = 10;

    enum Glyph { SORT, ALLOW }

    private final Glyph glyph;
    private final Consumer<SortIcon> action;

    SortIcon(Component message, Glyph glyph, Consumer<SortIcon> action) {
        super(0, 0, SIZE, SIZE, message);
        this.glyph = glyph;
        this.action = action;
    }

    @Override
    public void onPress(InputWithModifiers input) {
        action.accept(this);
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        int x = getX();
        int y = getY();
        boolean lit = isHovered() || isFocused()
                && net.minecraft.client.Minecraft.getInstance().getLastInputType().isKeyboard();
        g.fill(x, y, x + SIZE, y + SIZE, 0xFF373737);
        g.fill(x + 1, y + 1, x + SIZE - 1, y + SIZE - 1, lit ? 0xFFFFFFFF : 0xFFC6C6C6);
        int ink = 0xFF404040;
        if (glyph == Glyph.SORT) {
            // Three bars, longest first: "sort".
            g.fill(x + 2, y + 2, x + 8, y + 3, ink);
            g.fill(x + 2, y + 4, x + 7, y + 5, ink);
            g.fill(x + 2, y + 6, x + 5, y + 7, ink);
        } else {
            // An exclamation mark: the server must be allowed first.
            g.fill(x + 4, y + 2, x + 6, y + 6, ink);
            g.fill(x + 4, y + 7, x + 6, y + 8, ink);
        }
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, getMessage());
        if (active) {
            output.add(NarratedElementType.USAGE, Component.translatable("narration.button.usage.focused"));
        }
    }
}
