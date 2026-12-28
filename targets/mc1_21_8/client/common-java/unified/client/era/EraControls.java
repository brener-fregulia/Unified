package unified.client.era;

import java.util.List;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** 1.21.8 control calls. The value comes after the list: vanilla looks its position up in the values already set. */
public final class EraControls {
    private EraControls() {
    }

    /** A cycle button that starts at {@code value} and steps through {@code values}. */
    public static <T> CycleButton.Builder<T> cycle(Function<T, Component> text, T value, List<T> values) {
        return CycleButton.builder(text).withValues(values).withInitialValue(value);
    }

    @SafeVarargs
    public static <T> CycleButton.Builder<T> cycle(Function<T, Component> text, T value, T... values) {
        return cycle(text, value, List.of(values));
    }

    /** Lays the screen out again at its current size. */
    public static void init(Screen screen) {
        screen.init(Minecraft.getInstance(), screen.width, screen.height);
    }

    /** Limits a text widget to {@code width}: longer text is cut. */
    public static void fit(StringWidget text, int width) {
        text.setWidth(width); // vanilla cuts text at the widget's own width here
    }

    /** Makes the button's name its tooltip. */
    public static SpriteIconButton named(SpriteIconButton.Builder button, Component name) {
        SpriteIconButton built = button.build();
        built.setTooltip(Tooltip.create(name));
        return built;
    }
}
