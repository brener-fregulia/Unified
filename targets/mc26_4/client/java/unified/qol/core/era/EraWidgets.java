package unified.qol.core.era;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import org.lwjgl.sdl.SDLMouse;

/** 26.4 widget and input state (MV2.2 adapter): visibility setters; slot groups are screen widgets; SDL mouse. */
public final class EraWidgets {
    private EraWidgets() {}

    public static boolean visible(AbstractWidget widget) {
        return widget.isVisible();
    }

    public static void setVisible(AbstractWidget widget, boolean visible) {
        widget.setVisible(visible);
    }

    /** Whether a screen child is a vanilla slot group widget. */
    public static boolean slotGroup(Object child) {
        return child instanceof SlotGroup;
    }

    /** Left and right buttons together (a vanilla quick-craft drag), or the middle button. */
    public static boolean dragButtonsHeld(Minecraft mc) {
        int buttons = SDLMouse.nSDL_GetMouseState(0, 0);
        return (buttons & SDLMouse.SDL_BUTTON_LMASK) != 0 && (buttons & SDLMouse.SDL_BUTTON_RMASK) != 0
                || (buttons & SDLMouse.SDL_BUTTON_MMASK) != 0;
    }
}
