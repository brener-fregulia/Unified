package unified.qol.core.era;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashMap;
import java.util.Map;
import org.lwjgl.glfw.GLFW;

/**
 * Physical inputs before 26.3 (MV2.3 adapter): bindings store GLFW key symbols and GLFW mouse buttons. The keyboard map
 * works with SDL scancodes, which name the same physical keys as the constants 26.3 has under the same names.
 */
public final class EraInputs {
    /** SDL scancode, key symbol, in pairs. */
    private static final int[] KEYS = {
            4, InputConstants.KEY_A, 5, InputConstants.KEY_B, 6, InputConstants.KEY_C, 7, InputConstants.KEY_D,
            8, InputConstants.KEY_E, 9, InputConstants.KEY_F, 10, InputConstants.KEY_G, 11, InputConstants.KEY_H,
            12, InputConstants.KEY_I, 13, InputConstants.KEY_J, 14, InputConstants.KEY_K, 15, InputConstants.KEY_L,
            16, InputConstants.KEY_M, 17, InputConstants.KEY_N, 18, InputConstants.KEY_O, 19, InputConstants.KEY_P,
            20, InputConstants.KEY_Q, 21, InputConstants.KEY_R, 22, InputConstants.KEY_S, 23, InputConstants.KEY_T,
            24, InputConstants.KEY_U, 25, InputConstants.KEY_V, 26, InputConstants.KEY_W, 27, InputConstants.KEY_X,
            28, InputConstants.KEY_Y, 29, InputConstants.KEY_Z, 30, InputConstants.KEY_1, 31, InputConstants.KEY_2,
            32, InputConstants.KEY_3, 33, InputConstants.KEY_4, 34, InputConstants.KEY_5, 35, InputConstants.KEY_6,
            36, InputConstants.KEY_7, 37, InputConstants.KEY_8, 38, InputConstants.KEY_9, 39, InputConstants.KEY_0,
            40, InputConstants.KEY_RETURN, 41, InputConstants.KEY_ESCAPE, 42, InputConstants.KEY_BACKSPACE,
            43, InputConstants.KEY_TAB, 44, InputConstants.KEY_SPACE, 45, InputConstants.KEY_MINUS,
            46, InputConstants.KEY_EQUALS, 47, InputConstants.KEY_LBRACKET, 48, InputConstants.KEY_RBRACKET,
            49, InputConstants.KEY_BACKSLASH, 51, InputConstants.KEY_SEMICOLON, 52, InputConstants.KEY_APOSTROPHE,
            53, InputConstants.KEY_GRAVE, 54, InputConstants.KEY_COMMA, 55, InputConstants.KEY_PERIOD,
            56, InputConstants.KEY_SLASH, 57, InputConstants.KEY_CAPSLOCK, 58, InputConstants.KEY_F1,
            59, InputConstants.KEY_F2, 60, InputConstants.KEY_F3, 61, InputConstants.KEY_F4,
            62, InputConstants.KEY_F5, 63, InputConstants.KEY_F6, 64, InputConstants.KEY_F7,
            65, InputConstants.KEY_F8, 66, InputConstants.KEY_F9, 67, InputConstants.KEY_F10,
            68, InputConstants.KEY_F11, 69, InputConstants.KEY_F12, 70, InputConstants.KEY_PRINTSCREEN,
            71, InputConstants.KEY_SCROLLLOCK, 72, InputConstants.KEY_PAUSE, 73, InputConstants.KEY_INSERT,
            74, InputConstants.KEY_HOME, 75, InputConstants.KEY_PAGEUP, 76, InputConstants.KEY_DELETE,
            77, InputConstants.KEY_END, 78, InputConstants.KEY_PAGEDOWN, 79, InputConstants.KEY_RIGHT,
            80, InputConstants.KEY_LEFT, 81, InputConstants.KEY_DOWN, 82, InputConstants.KEY_UP,
            83, InputConstants.KEY_NUMLOCK, 85, InputConstants.KEY_MULTIPLY, 87, InputConstants.KEY_ADD,
            88, InputConstants.KEY_NUMPADENTER, 89, InputConstants.KEY_NUMPAD1, 90, InputConstants.KEY_NUMPAD2,
            91, InputConstants.KEY_NUMPAD3, 92, InputConstants.KEY_NUMPAD4, 93, InputConstants.KEY_NUMPAD5,
            94, InputConstants.KEY_NUMPAD6, 95, InputConstants.KEY_NUMPAD7, 96, InputConstants.KEY_NUMPAD8,
            97, InputConstants.KEY_NUMPAD9, 98, InputConstants.KEY_NUMPAD0, 103, InputConstants.KEY_NUMPADEQUALS,
            104, InputConstants.KEY_F13, 105, InputConstants.KEY_F14, 106, InputConstants.KEY_F15,
            107, InputConstants.KEY_F16, 108, InputConstants.KEY_F17, 109, InputConstants.KEY_F18,
            110, InputConstants.KEY_F19, 111, InputConstants.KEY_F20, 112, InputConstants.KEY_F21,
            113, InputConstants.KEY_F22, 114, InputConstants.KEY_F23, 115, InputConstants.KEY_F24,
            220, InputConstants.KEY_NUMPADCOMMA, 224, InputConstants.KEY_LCONTROL, 225, InputConstants.KEY_LSHIFT,
            226, InputConstants.KEY_LALT, 227, GLFW.GLFW_KEY_LEFT_SUPER, 228, InputConstants.KEY_RCONTROL,
            229, InputConstants.KEY_RSHIFT, 230, InputConstants.KEY_RALT, 231, GLFW.GLFW_KEY_RIGHT_SUPER
    };
    /** Where the numbers of raw system scancodes start, going down; key symbols stay well below 100,000. */
    private static final int RAW = -100_000;
    private static final Map<Integer, Integer> SCANCODES = new HashMap<>();
    private static final Map<Integer, Integer> SYMBOLS = new HashMap<>();

    static {
        for (int i = 0; i < KEYS.length; i += 2) {
            SCANCODES.put(KEYS[i + 1], KEYS[i]);
            SYMBOLS.put(KEYS[i], KEYS[i + 1]);
        }
    }

    private EraInputs() {}

    /**
     * The SDL scancode a bound key stands for. A key outside the table (a system scancode, F25) gets its own negative
     * number, so it is still one distinct input and {@link #key} returns it unchanged.
     */
    public static int scancode(InputConstants.Key key) {
        return key.getType() == InputConstants.Type.KEYSYM
                ? SCANCODES.getOrDefault(key.getValue(), -1 - key.getValue()) : RAW - key.getValue();
    }

    /** The key a binding stores for {@link #scancode}'s number; {@link InputConstants#UNKNOWN} when it has none. */
    public static InputConstants.Key key(int scancode) {
        if (scancode <= RAW) {
            return InputConstants.Type.SCANCODE.getOrCreate(RAW - scancode);
        }
        if (scancode < 0) {
            return InputConstants.Type.KEYSYM.getOrCreate(-1 - scancode);
        }
        Integer symbol = SYMBOLS.get(scancode);
        return symbol == null ? InputConstants.UNKNOWN : InputConstants.Type.KEYSYM.getOrCreate(symbol);
    }

    /** The SDL number (left 1, middle 2, right 3) of Minecraft's mouse button (left 0, right 1, middle 2). */
    public static int sdlButton(int button) {
        return switch (button) {
            case InputConstants.MOUSE_BUTTON_LEFT -> 1;
            case InputConstants.MOUSE_BUTTON_MIDDLE -> 2;
            case InputConstants.MOUSE_BUTTON_RIGHT -> 3;
            default -> button + 1;
        };
    }

    /** Minecraft's mouse button for an SDL number. */
    public static int button(int sdlButton) {
        return switch (sdlButton) {
            case 1 -> InputConstants.MOUSE_BUTTON_LEFT;
            case 2 -> InputConstants.MOUSE_BUTTON_MIDDLE;
            case 3 -> InputConstants.MOUSE_BUTTON_RIGHT;
            default -> sdlButton - 1;
        };
    }
}
