package unified.settings.ui;

import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

/**
 * The shared ON/OFF switch of a feature (library 1.2.0), drawn like the approved Unified: QoL workspace switch: a
 * green track with the knob on the right, a check and "ON", or a red track with the knob on the left, a cross and
 * "OFF"; gray when inactive. Knob side, symbol and text carry the state without relying on color. It only reports the
 * new value; the owning module validates, saves and applies it.
 */
public final class FeatureSwitch extends AbstractButton {
    public static final int WIDTH = 54;
    public static final int HEIGHT = 20;
    private static final int KNOB_W = 14;
    private static final int BORDER = 0xFF161616;
    private static final int GREEN = 0xFF3E7B3A;
    private static final int GREEN_HOVER = 0xFF4A8F45;
    private static final int RED = 0xFF8C3535;
    private static final int RED_HOVER = 0xFFA03E3E;
    private static final int GRAY = 0xFF4E4E4E;
    private static final int HIGHLIGHT = 0x30FFFFFF;
    private static final int SHADE = 0x40000000;
    private static final int KNOB_FACE = 0xFFEDEDED;
    private static final int KNOB_FACE_INACTIVE = 0xFFB8B8B8;
    private static final int KNOB_LIGHT = 0xFFFFFFFF;
    private static final int KNOB_DARK = 0xFF9A9A9A;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int TEXT_INACTIVE = 0xFFB0B0B0;

    private final Component featureName;
    private final Consumer<Boolean> onChange;
    private boolean on;

    /**
     * @param onChange receives the new value after each press, on the client thread
     */
    public FeatureSwitch(Component featureName, boolean on, Consumer<Boolean> onChange) {
        super(0, 0, WIDTH, HEIGHT, label(on));
        this.featureName = Objects.requireNonNull(featureName, "featureName");
        this.onChange = Objects.requireNonNull(onChange, "onChange");
        this.on = on;
    }

    public boolean isOn() {
        return on;
    }

    @Override
    public void onPress(InputWithModifiers input) {
        on = !on;
        setMessage(label(on));
        onChange.accept(on);
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        Font font = Minecraft.getInstance().font;
        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();
        boolean hot = active && isHovered();
        int track = !active ? GRAY : on ? (hot ? GREEN_HOVER : GREEN) : (hot ? RED_HOVER : RED);
        g.fill(x, y + 1, x + w, y + h - 1, BORDER);
        g.fill(x + 1, y, x + w - 1, y + h, BORDER);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, track);
        g.fill(x + 2, y + 1, x + w - 2, y + 2, HIGHLIGHT);
        g.fill(x + 2, y + h - 2, x + w - 2, y + h - 1, SHADE);
        int kx = on ? x + w - 2 - KNOB_W : x + 2;
        int ky = y + 2;
        int kh = h - 4;
        g.fill(kx, ky, kx + KNOB_W, ky + kh, BORDER);
        g.fill(kx + 1, ky + 1, kx + KNOB_W - 1, ky + kh - 1, active ? KNOB_FACE : KNOB_FACE_INACTIVE);
        g.fill(kx + 1, ky + 1, kx + KNOB_W - 1, ky + 2, KNOB_LIGHT);
        g.fill(kx + 1, ky + 1, kx + 2, ky + kh - 1, KNOB_LIGHT);
        g.fill(kx + 1, ky + kh - 2, kx + KNOB_W - 1, ky + kh - 1, KNOB_DARK);
        g.fill(kx + KNOB_W - 2, ky + 1, kx + KNOB_W - 1, ky + kh - 1, KNOB_DARK);
        String text = Component.translatable(on ? WorkspaceKeys.SWITCH_ON : WorkspaceKeys.SWITCH_OFF).getString();
        String content = on ? text + " ✔" : "✕ " + text;
        int freeLeft = on ? x + 3 : kx + KNOB_W;
        int freeRight = on ? kx : x + w - 3;
        int tx = freeLeft + (freeRight - freeLeft - font.width(content)) / 2;
        g.text(font, content, tx, y + (h - font.lineHeight) / 2 + 1, active ? TEXT : TEXT_INACTIVE, true);
        if (isFocused() && active) {
            g.outline(x - 1, y - 1, w + 2, h + 2, TEXT);
        }
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, Component.translatable(WorkspaceKeys.SWITCH_NARRATION, featureName,
                Component.translatable(on ? WorkspaceKeys.SWITCH_ON : WorkspaceKeys.SWITCH_OFF)));
        if (active) {
            output.add(NarratedElementType.USAGE, Component.translatable("narration.button.usage.focused"));
        }
    }

    private static Component label(boolean on) {
        return Component.translatable(on ? WorkspaceKeys.SWITCH_ON : WorkspaceKeys.SWITCH_OFF);
    }
}
