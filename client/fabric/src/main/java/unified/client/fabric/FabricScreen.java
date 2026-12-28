package unified.client.fabric;

import java.util.function.Consumer;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.resources.Identifier;
import unified.client.ScreenHooks;

/** Fabric keeps one set of events per screen and init; {@link Order} is an event phase. */
record FabricScreen(Screen screen) implements ScreenHooks {
    private static final Identifier FIRST = Identifier.fromNamespaceAndPath("unified_client", "first");
    private static final Identifier VIEW = Identifier.fromNamespaceAndPath("unified_client", "view");

    private static <T> void add(Event<T> event, Order order, T listener) {
        event.addPhaseOrdering(FIRST, VIEW);
        event.addPhaseOrdering(VIEW, Event.DEFAULT_PHASE);
        event.register(switch (order) {
            case FIRST -> FIRST;
            case VIEW -> VIEW;
            case NORMAL -> Event.DEFAULT_PHASE;
        }, listener);
    }

    @Override
    public void allowClick(Order order, Predicate<MouseButtonEvent> listener) {
        add(ScreenMouseEvents.allowMouseClick(screen), order, (s, event) -> listener.test(event));
    }

    @Override
    public void allowDrag(Order order, Predicate<MouseButtonEvent> listener) {
        add(ScreenMouseEvents.allowMouseDrag(screen), order, (s, event, dx, dy) -> listener.test(event));
    }

    @Override
    public void allowRelease(Order order, Predicate<MouseButtonEvent> listener) {
        add(ScreenMouseEvents.allowMouseRelease(screen), order, (s, event) -> listener.test(event));
    }

    @Override
    public void allowScroll(Order order, Scroll listener) {
        add(ScreenMouseEvents.allowMouseScroll(screen), order, (s, x, y, h, v) -> listener.allow(x, y, h, v));
    }

    @Override
    public void allowKey(Order order, Predicate<KeyEvent> listener) {
        add(ScreenKeyboardEvents.allowKeyPress(screen), order, (s, event) -> listener.test(event));
    }

    @Override
    public void beforeClick(Consumer<MouseButtonEvent> listener) {
        ScreenMouseEvents.beforeMouseClick(screen).register((s, event) -> listener.accept(event));
    }

    @Override
    public void afterClick(Runnable listener) {
        ScreenMouseEvents.afterMouseClick(screen).register((s, event, consumed) -> {
            listener.run();
            return consumed;
        });
    }

    @Override
    public void afterKey(Consumer<KeyEvent> listener) {
        ScreenKeyboardEvents.afterKeyPress(screen).register((s, event) -> listener.accept(event));
    }

    @Override
    public void beforeKeyRelease(Consumer<KeyEvent> listener) {
        ScreenKeyboardEvents.beforeKeyRelease(screen).register((s, event) -> listener.accept(event));
    }

    @Override
    public void afterTick(Runnable listener) {
        ScreenEvents.afterTick(screen).register(s -> listener.run());
    }

    @Override
    public void beforeExtract(Runnable listener) {
        EraHooks.beforeExtract(screen, listener);
    }

    @Override
    public void afterExtract(Consumer<GuiGraphicsExtractor> listener) {
        EraHooks.afterExtract(screen, listener);
    }

    @Override
    public void onRemove(Runnable listener) {
        ScreenEvents.remove(screen).register(s -> listener.run());
    }
}
