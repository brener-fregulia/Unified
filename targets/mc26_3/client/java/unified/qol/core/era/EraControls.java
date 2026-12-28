package unified.qol.core.era;

import java.util.List;
import java.util.function.Function;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Control calls whose signature changed in 1.21.11. */
public final class EraControls {
    private EraControls() {
    }

    /** A cycle button that starts at {@code value} and steps through {@code values}. */
    public static <T> CycleButton.Builder<T> cycle(Function<T, Component> text, T value, List<T> values) {
        return CycleButton.builder(text, value).withValues(values);
    }

    @SafeVarargs
    public static <T> CycleButton.Builder<T> cycle(Function<T, Component> text, T value, T... values) {
        return cycle(text, value, List.of(values));
    }

    /** Lays the screen out again at its current size. */
    public static void init(Screen screen) {
        screen.init(screen.width, screen.height);
    }
}
