package unified.settings.neoforgetest;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/** The key presses of this test (1.21.8). */
final class TestKeys {
    private TestKeys() {
    }

    /** Enter on the focused button. */
    static void enter(Button button) {
        button.onPress();
    }

    /** A key as NeoForge tells its listeners of it after the screen. */
    static void pressed(Screen screen, int key) {
        NeoForge.EVENT_BUS.post(new ScreenEvent.KeyPressed.Post(screen, key, 0, 0));
    }
}
