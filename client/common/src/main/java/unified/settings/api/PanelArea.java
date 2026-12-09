package unified.settings.api;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

/** Where and how a module adds one feature's panel. */
public interface PanelArea {
    Screen getScreen();

    Font getFont();

    int getX();

    int getY();

    int getWidth();

    /** Height available below {@link #getY()} for the header and the scrolling content. */
    int getHeight();

    /** A setting the sidebar search led to, to scroll into view and highlight; null otherwise. */
    @Nullable String getRevealSetting();

    /** Adds a widget to the screen, after the sidebar in focus order. */
    <T extends GuiEventListener & Renderable & NarratableEntry> T add(T widget);
}
