package unified.client.era;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Util;

/** The same access on Minecraft 26.1.x (MV2.3 adapter): the screen and overlay belong to Minecraft itself. */
public final class ClientEra {
    /** The keyboard input type. */
    public static final InputConstants.Type KEYBOARD = InputConstants.Type.KEYSYM;

    private ClientEra() {}

    /** The open screen, or {@code null} in the game. */
    public static Screen screen(Minecraft mc) {
        return mc.screen;
    }

    public static void open(Minecraft mc, Screen screen) {
        mc.setScreen(screen);
    }

    /** The loading overlay, or {@code null}. */
    public static Overlay overlay(Minecraft mc) {
        return mc.getOverlay();
    }

    public static ToastManager toasts(Minecraft mc) {
        return mc.getToastManager();
    }

    /** Opens a folder in the system's file manager. */
    public static void openPath(Path path) {
        Util.getPlatform().openPath(path);
    }
}
