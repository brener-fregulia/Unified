package unified.client.forge;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraftforge.client.event.ScreenEvent;
import unified.client.HeldKeys;

/** What a Forge screen event says of the input. A target whose events carry it differently has its own version. */
final class ScreenInput {
    private ScreenInput() {
    }

    static MouseButtonEvent mouse(ScreenEvent.MouseButtonPressed.Pre event) {
        return event.getInfo();
    }

    static MouseButtonEvent mouse(ScreenEvent.MouseButtonReleased.Pre event) {
        return mouse(event.getMouseX(), event.getMouseY(), event.getButton());
    }

    static MouseButtonEvent mouse(ScreenEvent.MouseDragged.Pre event) {
        return mouse(event.getMouseX(), event.getMouseY(), event.getMouseButton());
    }

    static KeyEvent key(ScreenEvent.KeyPressed event) {
        return event.getInfo();
    }

    static KeyEvent key(ScreenEvent.KeyReleased event) {
        return event.getInfo();
    }

    /** Forge's drag and release events carry only the button; vanilla's event also has the modifier keys. */
    private static MouseButtonEvent mouse(double x, double y, int button) {
        int modifiers = (HeldKeys.shift() ? InputConstants.MOD_SHIFT : 0)
                | (HeldKeys.control() ? InputConstants.MOD_CONTROL : 0)
                | (HeldKeys.alt() ? InputConstants.MOD_ALT : 0);
        return new MouseButtonEvent(x, y, new MouseButtonInfo(button, modifiers));
    }
}
