package unified.qol.core.era;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.screens.debug.DebugOptionsScreen;
import unified.qol.mixin.DebugOptionsScreenAccessor;

/** The entry list of vanilla's F3 + F6 screen: private in 1.21.10, so found among the widgets. */
public final class EraDebugOptions {
    private EraDebugOptions() {
    }

    /** Null while the screen has no list. */
    public static AbstractSelectionList<?> list(DebugOptionsScreen screen) {
        for (var child : screen.children()) {
            if (child instanceof AbstractSelectionList<?> list) {
                return list;
            }
        }
        return null;
    }

    /** Shows the entries that match {@code text}. */
    public static void search(DebugOptionsScreen screen, String text) {
        ((DebugOptionsScreenAccessor) screen).qolUnified$searchBox().setValue(text); // its listener filters the list
    }

    /** Whether the full F3 overlay is shown. */
    public static boolean f3Visible(Minecraft mc) {
        return mc.debugEntries.isF3Visible();
    }
}
