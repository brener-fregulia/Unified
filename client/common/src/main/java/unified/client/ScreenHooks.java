package unified.client;

import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/**
 * The events of one screen, from one init to the next: a screen starts again without listeners when it is initialized
 * again, so features add theirs from {@link LoaderHooks#onScreenInit}. An {@code allow} listener that answers false
 * consumes the input: later listeners and Minecraft never see it.
 */
public interface ScreenHooks {
    /** Who sees an input first; listeners of the same order run as they were added. */
    enum Order {
        /** Shulker Access: it owns its panel, its gestures and the wait for a running request. */
        FIRST,
        /** A box shown in place of its parent's storage (Inventory Tabs, SA3.1). */
        VIEW,
        NORMAL
    }

    interface Scroll {
        boolean allow(double x, double y, double horizontal, double vertical);
    }

    void allowClick(Order order, Predicate<MouseButtonEvent> listener);

    void allowDrag(Order order, Predicate<MouseButtonEvent> listener);

    void allowRelease(Order order, Predicate<MouseButtonEvent> listener);

    void allowScroll(Order order, Scroll listener);

    void allowKey(Order order, Predicate<KeyEvent> listener);

    /** Before an allowed click reaches the screen. */
    void beforeClick(Consumer<MouseButtonEvent> listener);

    /** After the screen handled an allowed click. */
    void afterClick(Runnable listener);

    void afterKey(Consumer<KeyEvent> listener);

    /** A key was released, before the screen sees it. */
    void beforeKeyRelease(Consumer<KeyEvent> listener);

    void afterTick(Runnable listener);

    /** Before the screen draws. */
    void beforeExtract(Runnable listener);

    /** On top of the whole screen. */
    void afterExtract(Consumer<GuiGraphicsExtractor> listener);

    /** The screen was closed or replaced. */
    void onRemove(Runnable listener);
}
