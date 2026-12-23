package unified.qol.core.era;

import com.mojang.blaze3d.platform.InputConstants;

/**
 * Physical inputs on 26.3 and 26.4 (MV2.3 adapter): bindings store SDL scancodes and SDL mouse buttons already.
 */
public final class EraInputs {
    private EraInputs() {}

    /** The SDL scancode a bound key stands for. */
    public static int scancode(InputConstants.Key key) {
        return key.getValue();
    }

    /** The key a binding stores for an SDL scancode. */
    public static InputConstants.Key key(int scancode) {
        return InputConstants.Type.KEYBOARD.getOrCreate(scancode);
    }

    /** The SDL number (left 1, middle 2, right 3) of Minecraft's mouse button. */
    public static int sdlButton(int button) {
        return button;
    }

    /** Minecraft's mouse button for an SDL number. */
    public static int button(int sdlButton) {
        return sdlButton;
    }
}
