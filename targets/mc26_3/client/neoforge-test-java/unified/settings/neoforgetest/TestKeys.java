package unified.settings.neoforgetest;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/** The key presses of this test (version adapter). */
final class TestKeys {
    private TestKeys() {
    }

    /** Enter on the focused button. */
    static void enter(Button button) {
        button.onPress(key(InputConstants.KEY_RETURN));
    }

    /** A key as NeoForge tells its listeners of it after the screen. */
    static void pressed(Screen screen, int key) {
        NeoForge.EVENT_BUS.post(new ScreenEvent.KeyPressed.Post(screen, key(key)));
    }

    /** A key press without modifiers; since 26.4 the event also says whether it is a repeat. */
    private static KeyEvent key(int key) {
        try {
            var constructor = KeyEvent.class.getConstructors()[0];
            return (KeyEvent) (constructor.getParameterCount() == 3 ? constructor.newInstance(key, 0, 0)
                    : constructor.newInstance(key, 0, 0, false));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
