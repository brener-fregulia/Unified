package unified.client.neoforge;

import net.neoforged.neoforge.client.event.ScreenEvent;
import unified.client.era.KeyEvent;
import unified.client.era.MouseButtonEvent;

/** What a NeoForge screen event says of the input (1.21.8: positions, buttons and key codes). */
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
