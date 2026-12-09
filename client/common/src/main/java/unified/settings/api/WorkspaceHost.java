package unified.settings.api;

import net.minecraft.network.chat.Component;

/** What the screen offers a module's workspace. */
public interface WorkspaceHost {
    /** Shows {@code text} on the footer message line (red when {@code error}); an empty text hides the line. */
    void setMessage(Component text, boolean error);

    /** Whether the footer currently shows an error. */
    boolean messageIsError();

    /** Rebuilds the screen on the next tick, outside the widget event being handled. */
    void requestRebuild();

    /** Rebuilds the screen now. */
    void rebuildNow();
}
