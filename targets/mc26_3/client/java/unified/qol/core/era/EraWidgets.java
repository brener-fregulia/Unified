package unified.qol.core.era;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;

/** 26.3 widget and input state (MV2.2 adapter): visibility is a public field; slots are not screen widgets. */
public final class EraWidgets {
    private EraWidgets() {}

    public static boolean visible(AbstractWidget widget) {
        return widget.visible;
    }

    public static void setVisible(AbstractWidget widget, boolean visible) {
        widget.visible = visible;
    }

    /** Whether a screen child is a vanilla slot group widget (26.4 only). */
    public static boolean slotGroup(Object child) {
        return false;
    }

    /** Left and right buttons together (a vanilla quick-craft drag), or the middle button. */
    public static boolean dragButtonsHeld(Minecraft mc) {
        return mc.mouseHandler.isLeftPressed() && mc.mouseHandler.isRightPressed()
                || mc.mouseHandler.isMiddlePressed();
    }
}
