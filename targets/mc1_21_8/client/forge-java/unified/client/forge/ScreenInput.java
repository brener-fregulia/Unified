package unified.client.forge;

import net.minecraftforge.client.event.ScreenEvent;
import unified.client.era.KeyEvent;
import unified.client.era.MouseButtonEvent;

/** What a Forge screen event says of the input (1.21.8: positions, buttons and key codes). */
final class ScreenInput {
    private ScreenInput() {
    }

    static MouseButtonEvent mouse(ScreenEvent.MouseButtonPressed.Pre event) {
        return MouseButtonEvent.of(event.getMouseX(), event.getMouseY(), event.getButton());
    }

    static MouseButtonEvent mouse(ScreenEvent.MouseButtonReleased.Pre event) {
        return MouseButtonEvent.of(event.getMouseX(), event.getMouseY(), event.getButton());
    }

    static MouseButtonEvent mouse(ScreenEvent.MouseDragged.Pre event) {
        return MouseButtonEvent.of(event.getMouseX(), event.getMouseY(), event.getMouseButton());
    }

    static KeyEvent key(ScreenEvent.KeyPressed event) {
        return KeyEvent.of(event.getKeyCode(), event.getScanCode(), event.getModifiers());
    }

    static KeyEvent key(ScreenEvent.KeyReleased event) {
        return KeyEvent.of(event.getKeyCode(), event.getScanCode(), event.getModifiers());
    }
}
