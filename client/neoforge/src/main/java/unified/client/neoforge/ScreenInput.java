package unified.client.neoforge;

import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** What a NeoForge screen event says of the input. A target whose events carry it differently has its own version. */
final class ScreenInput {
    private ScreenInput() {
    }

    static MouseButtonEvent mouse(ScreenEvent.MouseButtonPressed.Pre event) {
        return event.getMouseButtonEvent();
    }

    static MouseButtonEvent mouse(ScreenEvent.MouseButtonReleased.Pre event) {
        return event.getMouseButtonEvent();
    }

    static MouseButtonEvent mouse(ScreenEvent.MouseDragged.Pre event) {
        return event.getMouseButtonEvent();
    }

    static KeyEvent key(ScreenEvent.KeyPressed event) {
        return event.getKeyEvent();
    }

    static KeyEvent key(ScreenEvent.KeyReleased event) {
        return event.getKeyEvent();
    }
}
