package unified.qol.core.gui;

import java.util.List;

/**
 * The screen facts a layout depends on. {@code obstacles} are other visible widgets the rows must not cover; the
 * caller's list is kept as given (not copied: an input is built every client tick) and must not change afterwards.
 */
public record GuiLayoutInput(int screenWidth, int screenHeight, int containerLeft, int containerTop,
        int containerWidth, List<GuiRect> obstacles) {
}
