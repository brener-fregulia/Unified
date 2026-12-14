package unified.settings.ui;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * One entry of the horizontal module selector (unified-settings-integration.md §31, SC9.3 addendum). A 20 px button,
 * so mouse, Enter/Space, Tab and narration work like vanilla; Left/Right move to the previous or next module. The
 * active module is marked with a background and an accent line; the label is truncated with "..." on narrow windows
 * and the full name stays in the tooltip.
 */
public final class ModuleTab extends AbstractButton {
    public static final int HEIGHT = 20;
    private static final int ACTIVE_BG = 0x50FFFFFF;
    private static final int HOVER_BG = 0x28FFFFFF;
    private static final int IDLE_BG = 0x20000000;
    private static final int ACCENT = 0xFFFFD866;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int MUTED = 0xFFC8C8C8;

    private final Font font;
    private final String moduleId;
    private final boolean selected;
    private final Runnable press;
    /** Called with -1 or +1 for Left / Right. */
    private final IntConsumer step;

    public ModuleTab(Font font, String moduleId, Component label, boolean selected, Runnable press, IntConsumer step) {
        super(0, 0, 60, HEIGHT, label);
        this.font = font;
        this.moduleId = moduleId;
        this.selected = selected;
        this.press = press;
        this.step = step;
    }

    public String moduleId() {
        return moduleId;
    }

    /** Whether this tab is the active module. */
    public boolean selected() {
        return selected;
    }

    @Override
    public void onPress(InputWithModifiers input) {
        press.run();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_RIGHT || event.key() == InputConstants.KEY_LEFT) {
            step.accept(event.key() == InputConstants.KEY_RIGHT ? 1 : -1);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();
        if (selected) {
            g.fill(x, y, x + w, y + h, ACTIVE_BG);
            g.fill(x, y + h - 2, x + w, y + h, ACCENT);
        } else if (isHovered() || isFocused()) {
            g.fill(x, y, x + w, y + h, HOVER_BG);
        } else {
            g.fill(x, y, x + w, y + h, IDLE_BG);
        }
        if (isFocused()) {
            g.outline(x, y, w, h, TEXT);
        }
        String text = fit(getMessage().getString(), w - 8);
        int tx = x + (w - font.width(text)) / 2;
        g.text(font, text, tx, y + (h - font.lineHeight) / 2, selected ? TEXT : MUTED, true);
    }

    private String fit(String text, int width) {
        if (font.width(text) <= width) {
            return text;
        }
        return font.plainSubstrByWidth(text, Math.max(0, width - font.width("..."))) + "...";
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        Component state = selected ? Component.translatable(WorkspaceKeys.NAV_SELECTED) : Component.empty();
        output.add(NarratedElementType.TITLE, Component.translatable(WorkspaceKeys.MODULE_TAB_NARRATION, getMessage())
                .append(" ").append(state));
        output.add(NarratedElementType.USAGE, Component.translatable("narration.button.usage.focused"));
    }
}
