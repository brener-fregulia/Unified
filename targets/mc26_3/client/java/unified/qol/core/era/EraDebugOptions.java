package unified.qol.core.era;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.screens.debug.DebugOptionsScreen;

/** The entry list of vanilla's F3 + F6 screen. */
public final class EraDebugOptions {
    private EraDebugOptions() {
    }

    /** Null while the screen has no list. */
    public static AbstractSelectionList<?> list(DebugOptionsScreen screen) {
        return screen.getOptionList();
    }

    /** Shows the entries that match {@code text}. */
    public static void search(DebugOptionsScreen screen, String text) {
        screen.getOptionList().updateSearch(text);
    }

    /** Whether the full F3 overlay is shown. */
    public static boolean f3Visible(Minecraft mc) {
        return mc.debugEntries.isOverlayVisible();
    }
}
