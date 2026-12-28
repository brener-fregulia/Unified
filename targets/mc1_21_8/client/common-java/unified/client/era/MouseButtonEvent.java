package unified.client.era;

import org.lwjgl.glfw.GLFW;
import unified.client.HeldKeys;

/** A mouse button's press, drag or release as the shared sources see it. This release names no modifiers with it. */
public record MouseButtonEvent(double x, double y, int button, int modifiers) implements InputWithModifiers {
    /** With the modifier keys held now, which is what vanilla's own click handling asks here. */
    public static MouseButtonEvent of(double x, double y, int button) {
        int modifiers = (HeldKeys.shift() ? GLFW.GLFW_MOD_SHIFT : 0) | (HeldKeys.control() ? GLFW.GLFW_MOD_CONTROL : 0)
                | (HeldKeys.alt() ? GLFW.GLFW_MOD_ALT : 0);
        return new MouseButtonEvent(x, y, button, modifiers);
    }
}
