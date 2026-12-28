package unified.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.InputQuirks;
import net.minecraft.client.input.KeyEvent;

/** The modifier keys held now, and which key a press was (version adapter). */
public final class HeldKeys {
    /** macOS: vanilla's own shortcuts take Command where other systems take Control. */
    public static final boolean COMMAND_FOR_CONTROL = InputQuirks.REPLACE_CTRL_KEY_WITH_CMD_KEY;

    private HeldKeys() {
    }

    /** Whether the press is this mapping's key. */
    public static boolean matches(KeyMapping mapping, KeyEvent event) {
        return mapping.matches(event);
    }

    public static InputConstants.Key key(KeyEvent event) {
        return InputConstants.getKey(event);
    }

    public static boolean shift() {
        return Minecraft.getInstance().hasShiftDown();
    }

    public static boolean control() {
        return Minecraft.getInstance().hasControlDown();
    }

    public static boolean alt() {
        return Minecraft.getInstance().hasAltDown();
    }
}
