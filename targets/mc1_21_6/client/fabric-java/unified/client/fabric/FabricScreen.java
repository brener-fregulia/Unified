package unified.client.fabric;

import java.util.function.Consumer;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import unified.client.ScreenDrags;
import unified.client.ScreenHooks;
import unified.client.era.KeyEvent;
import unified.client.era.MouseButtonEvent;

/** 1.21.6: the events carry separate values. Fabric keeps one set of events per screen and init; {@link Order} is an event phase. */
record FabricScreen(Screen screen) implements ScreenHooks {
    private static final ResourceLocation FIRST = ResourceLocation.fromNamespaceAndPath("unified_client", "first");
    private static final ResourceLocation VIEW = ResourceLocation.fromNamespaceAndPath("unified_client", "view");

    static {
        // Fabric's own events start empty with every init; each feature makes its own FabricScreen after it.
        ScreenEvents.BEFORE_INIT.register((minecraft, opened, width, height) -> ScreenDrags.beforeInit());
    }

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
        add(ScreenMouseEvents.allowMouseClick(screen), order, (s, x, y, b) -> listener.test(MouseButtonEvent.of(x, y, b)));
    }

    @Override
    public void allowDrag(Order order, Predicate<MouseButtonEvent> listener) {
        ScreenDrags.allow(screen, order, listener); // Fabric API has no drag event here
    }

    @Override
    public void allowRelease(Order order, Predicate<MouseButtonEvent> listener) {
        add(ScreenMouseEvents.allowMouseRelease(screen), order, (s, x, y, b) -> listener.test(MouseButtonEvent.of(x, y, b)));
    }

    @Override
    public void allowScroll(Order order, Scroll listener) {
        add(ScreenMouseEvents.allowMouseScroll(screen), order, (s, x, y, h, v) -> listener.allow(x, y, h, v));
    }

    @Override
    public void allowKey(Order order, Predicate<KeyEvent> listener) {
        add(ScreenKeyboardEvents.allowKeyPress(screen), order, (s, k, c, m) -> listener.test(new KeyEvent(k, c, m)));
    }

    @Override
    public void beforeClick(Consumer<MouseButtonEvent> listener) {
        ScreenMouseEvents.beforeMouseClick(screen).register((s, x, y, b) -> listener.accept(MouseButtonEvent.of(x, y, b)));
    }

    @Override
    public void afterClick(Runnable listener) {
        ScreenMouseEvents.afterMouseClick(screen).register((s, x, y, b) -> listener.run());
    }

    @Override
    public void afterKey(Consumer<KeyEvent> listener) {
        ScreenKeyboardEvents.afterKeyPress(screen).register((s, k, c, m) -> listener.accept(new KeyEvent(k, c, m)));
    }

    @Override
    public void beforeKeyRelease(Consumer<KeyEvent> listener) {
        ScreenKeyboardEvents.beforeKeyRelease(screen).register((s, k, c, m) -> listener.accept(new KeyEvent(k, c, m)));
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
    public void afterExtract(Consumer<GuiGraphics> listener) {
        EraHooks.afterExtract(screen, listener);
    }

    @Override
    public void onRemove(Runnable listener) {
        ScreenEvents.remove(screen).register(s -> listener.run());
    }
}
