package unified.client.era;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.gui.screens.Screen;

/** Client access every Unified screen needs, as Minecraft 26.3 and 26.4 offer it (MV2.3 adapter). */
public final class ClientEra {
    /** The keyboard input type. */
    public static final InputConstants.Type KEYBOARD = InputConstants.Type.KEYBOARD;

    private ClientEra() {}

    /** The open screen, or {@code null} in the game. */
    public static Screen screen(Minecraft mc) {
        return mc.gui.screen();
    }

    public static void open(Minecraft mc, Screen screen) {
        mc.gui.setScreen(screen);
    }

    /** The loading overlay, or {@code null}. */
    public static Overlay overlay(Minecraft mc) {
        return mc.gui.overlay();
    }

    public static ToastManager toasts(Minecraft mc) {
        return mc.gui.toastManager();
    }

    /** Opens a folder in the system's file manager. */
    public static void openPath(Path path) {
        Blaze3D.openPath(path);
    }
}
