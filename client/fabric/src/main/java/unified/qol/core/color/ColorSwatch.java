package unified.qol.core.color;

import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

/**
 * A compact square showing one color (enhanced-debug-v1.md §5.2): a dark border, the color, a white outline while
 * hovered or focused. Pressing it reports itself; the caller opens the {@link ColorPickerScreen}. Shared by Enhanced
 * Debug's F3 + F6 rows, the Unified debug metric rows and the picker's presets.
 */
public final class ColorSwatch extends AbstractButton {
    public static final String NARRATION = "qol_unified.color_picker.swatch.narration";
    private static final int BORDER = 0xFF101010;
    private static final int FOCUS = 0xFFFFFFFF;

    private final Component subject;
    private final Consumer<ColorSwatch> onPress;
    private int rgb;
    private boolean described;

    /**
     * @param subject what the color belongs to, for narration and the tooltip
     */
    public ColorSwatch(int x, int y, int size, Component subject, int rgb, Consumer<ColorSwatch> onPress) {
        super(x, y, size, size, Component.empty());
        this.subject = subject;
        this.onPress = onPress;
        setRgb(rgb);
    }

    public int rgb() {
        return rgb;
    }

    /** Shows another color; free when the color is unchanged, so rows may call it every frame. */
    public void setRgb(int rgb) {
        if ((rgb & Rgb.MAX) == this.rgb && described) {
            return;
        }
        described = true;
        this.rgb = rgb & Rgb.MAX;
        Component text = Component.translatable(NARRATION, subject, Rgb.hex(this.rgb));
        setMessage(text);
        setTooltip(Tooltip.create(text));
    }

    @Override
    public void onPress(InputWithModifiers input) {
        onPress.accept(this);
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();
        boolean lit = active && (isHovered() || isFocused());
        g.fill(x, y, x + w, y + h, lit ? FOCUS : BORDER);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, BORDER);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, active ? Rgb.argb(rgb) : 0xFF000000 | ((rgb >> 1) & 0x7F7F7F));
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, getMessage());
        if (active) {
            output.add(NarratedElementType.USAGE, Component.translatable("narration.button.usage.focused"));
        }
    }
}
