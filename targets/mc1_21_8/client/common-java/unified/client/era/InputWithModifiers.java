package unified.client.era;

import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;

/**
 * 1.21.8 passes a key or button and its modifiers as separate values; 1.21.9 put them in one object with these
 * questions. The name table ({@code spread} rules) turns one form into the other, so the shared sources know one.
 */
public interface InputWithModifiers {
    /** A press this release describes no further: a button's {@code onPress()}. */
    static InputWithModifiers of() {
        return () -> 0;
    }

    int modifiers();

    default boolean hasShiftDown() {
        return (modifiers() & GLFW.GLFW_MOD_SHIFT) != 0;
    }

    default boolean hasAltDown() {
        return (modifiers() & GLFW.GLFW_MOD_ALT) != 0;
    }

    default boolean hasControlDown() {
        return (modifiers() & GLFW.GLFW_MOD_CONTROL) != 0;
    }

    /** Vanilla's own question for shortcuts here: Command on macOS, Control elsewhere. */
    default boolean hasControlDownWithQuirk() {
        return Screen.hasControlDown();
    }
}
