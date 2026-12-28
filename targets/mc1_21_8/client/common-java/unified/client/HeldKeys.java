package unified.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import unified.client.era.KeyEvent;

/** The modifier keys held now; 1.21.8 asks its screen class. */
public final class HeldKeys {
    /** macOS: vanilla's own shortcuts take Command where other systems take Control. */
    public static final boolean COMMAND_FOR_CONTROL = Minecraft.ON_OSX;

    private HeldKeys() {
    }

    /** Whether the press is this mapping's key. */
    public static boolean matches(KeyMapping mapping, KeyEvent event) {
        return mapping.matches(event.key(), event.scancode());
    }

    public static InputConstants.Key key(KeyEvent event) {
        return InputConstants.getKey(event.key(), event.scancode());
    }

    public static boolean shift() {
        return Screen.hasShiftDown();
    }

    public static boolean control() {
        return Screen.hasControlDown();
    }

    public static boolean alt() {
        return Screen.hasAltDown();
    }
}
