package unified.client.forge;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraftforge.client.event.ScreenEvent;
import unified.client.LoaderHooks;
import unified.client.ScreenHooks;
import unified.client.era.ClientEra;

/**
 * Forge's global screen events as listeners of one screen ({@link ScreenHooks}). A screen gets a fresh set each time
 * it is initialized and loses it when it closes. Client thread only.
 */
public final class ForgeScreens {
    private static ForgeScreens installed;

    private final List<LoaderHooks.ScreenInit> inits = new ArrayList<>();
    private final Map<Screen, Listeners> screens = new IdentityHashMap<>();

    void onInit(LoaderHooks.ScreenInit listener) {
        inits.add(listener);
    }

    ScreenHooks of(Screen screen) {
        return screens.computeIfAbsent(screen, s -> new Listeners());
    }

    /** The open screen ticked. */
    void tick() {
        Listeners listeners = screens.get(ClientEra.screen(Minecraft.getInstance()));
        if (listeners != null) {
            listeners.afterTick.forEach(Runnable::run);
        }
    }

    /** Runs a screen's own repositioning; one that did not initialize the screen again counts as an initialization. */
    public static void reposition(Screen screen, Runnable original) {
        ForgeScreens hooks = installed;
        Listeners before = hooks == null ? null : hooks.screens.get(screen);
        original.run();
        if (before != null && hooks.screens.get(screen) == before) {
            hooks.initialized(screen);
        }
    }

    private void initialized(Screen screen) {
        screens.put(screen, new Listeners());
        for (LoaderHooks.ScreenInit init : inits) {
            init.init(Minecraft.getInstance(), screen);
        }
    }

    void install() {
        installed = this;
        ScreenEvent.Init.Post.BUS.addListener(event -> initialized(event.getScreen()));
        ScreenEvent.Closing.BUS.addListener(event -> {
            Listeners listeners = screens.remove(event.getScreen());
            if (listeners != null) {
                listeners.onRemove.forEach(Runnable::run);
            }
        });
        ScreenEvent.MouseButtonPressed.Pre.BUS.addListener(event -> {
            Listeners listeners = screens.get(event.getScreen());
            if (listeners == null) {
                return false;
            }
            if (!listeners.clicks.allow(l -> l.test(event.getInfo()))) {
                return true;
            }
            listeners.beforeClick.forEach(l -> l.accept(event.getInfo()));
            return false;
        });
        ScreenEvent.MouseButtonPressed.Post.BUS.addListener(event -> {
            Listeners listeners = screens.get(event.getScreen());
            if (listeners != null) {
                listeners.afterClick.forEach(Runnable::run);
            }
        });
        ScreenEvent.MouseDragged.Pre.BUS.addListener(event -> {
            Listeners listeners = screens.get(event.getScreen());
            return listeners != null && !listeners.drags.allow(l -> l.test(
                    mouse(event.getMouseX(), event.getMouseY(), event.getMouseButton())));
        });
        ScreenEvent.MouseButtonReleased.Pre.BUS.addListener(event -> {
            Listeners listeners = screens.get(event.getScreen());
            return listeners != null && !listeners.releases.allow(l -> l.test(
                    mouse(event.getMouseX(), event.getMouseY(), event.getButton())));
        });
        ScreenEvent.MouseScrolled.Pre.BUS.addListener(event -> {
            Listeners listeners = screens.get(event.getScreen());
            return listeners != null && !listeners.scrolls.allow(l -> l.allow(event.getMouseX(), event.getMouseY(),
                    event.getDeltaX(), event.getDeltaY()));
        });
        ScreenEvent.KeyPressed.Pre.BUS.addListener(event -> {
            Listeners listeners = screens.get(event.getScreen());
            return listeners != null && !listeners.keys.allow(l -> l.test(event.getInfo()));
        });
        ScreenEvent.KeyPressed.Post.BUS.addListener(event -> {
            Listeners listeners = screens.get(event.getScreen());
            if (listeners != null) {
                listeners.afterKey.forEach(l -> l.accept(event.getInfo()));
            }
        });
        ScreenEvent.KeyReleased.Pre.BUS.addListener(event -> {
            Listeners listeners = screens.get(event.getScreen());
            if (listeners != null) {
                listeners.beforeKeyRelease.forEach(l -> l.accept(event.getInfo()));
            }
        });
        ScreenEvent.Render.Pre.BUS.addListener(event -> {
            Listeners listeners = screens.get(event.getScreen());
            if (listeners != null) {
                listeners.beforeExtract.forEach(Runnable::run);
            }
        });
        ScreenEvent.Render.Post.BUS.addListener(event -> {
            Listeners listeners = screens.get(event.getScreen());
            if (listeners != null) {
                listeners.afterExtract.forEach(l -> l.accept(event.getGuiGraphics()));
            }
        });
    }

    /** Forge's drag and release events carry only the button; vanilla's event also has the modifier keys. */
    private static MouseButtonEvent mouse(double x, double y, int button) {
        Minecraft minecraft = Minecraft.getInstance();
        int modifiers = (minecraft.hasShiftDown() ? InputConstants.MOD_SHIFT : 0)
                | (minecraft.hasControlDown() ? InputConstants.MOD_CONTROL : 0)
                | (minecraft.hasAltDown() ? InputConstants.MOD_ALT : 0);
        return new MouseButtonEvent(x, y, new MouseButtonInfo(button, modifiers));
    }

    /** Listeners by order, then as added; the first that refuses ends it. */
    private static final class Ordered<T> {
        private final List<List<T>> byOrder = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());

        void add(ScreenHooks.Order order, T listener) {
            byOrder.get(order.ordinal()).add(listener);
        }

        boolean allow(Predicate<T> ask) {
            for (List<T> listeners : byOrder) {
                for (T listener : List.copyOf(listeners)) {
                    if (!ask.test(listener)) {
                        return false;
                    }
                }
            }
            return true;
        }
    }

    private static final class Listeners implements ScreenHooks {
        private final Ordered<Predicate<MouseButtonEvent>> clicks = new Ordered<>();
        private final Ordered<Predicate<MouseButtonEvent>> drags = new Ordered<>();
        private final Ordered<Predicate<MouseButtonEvent>> releases = new Ordered<>();
        private final Ordered<Scroll> scrolls = new Ordered<>();
        private final Ordered<Predicate<KeyEvent>> keys = new Ordered<>();
        private final List<Consumer<MouseButtonEvent>> beforeClick = new ArrayList<>();
        private final List<Runnable> afterClick = new ArrayList<>();
        private final List<Consumer<KeyEvent>> afterKey = new ArrayList<>();
        private final List<Consumer<KeyEvent>> beforeKeyRelease = new ArrayList<>();
        private final List<Runnable> afterTick = new ArrayList<>();
        private final List<Runnable> beforeExtract = new ArrayList<>();
        private final List<Consumer<GuiGraphicsExtractor>> afterExtract = new ArrayList<>();
        private final List<Runnable> onRemove = new ArrayList<>();

        @Override
        public void allowClick(Order order, Predicate<MouseButtonEvent> listener) {
            clicks.add(order, listener);
        }

        @Override
        public void allowDrag(Order order, Predicate<MouseButtonEvent> listener) {
            drags.add(order, listener);
        }

        @Override
        public void allowRelease(Order order, Predicate<MouseButtonEvent> listener) {
            releases.add(order, listener);
        }

        @Override
        public void allowScroll(Order order, Scroll listener) {
            scrolls.add(order, listener);
        }

        @Override
        public void allowKey(Order order, Predicate<KeyEvent> listener) {
            keys.add(order, listener);
        }

        @Override
        public void beforeClick(Consumer<MouseButtonEvent> listener) {
            beforeClick.add(listener);
        }

        @Override
        public void afterClick(Runnable listener) {
            afterClick.add(listener);
        }

        @Override
        public void afterKey(Consumer<KeyEvent> listener) {
            afterKey.add(listener);
        }

        @Override
        public void beforeKeyRelease(Consumer<KeyEvent> listener) {
            beforeKeyRelease.add(listener);
        }

        @Override
        public void afterTick(Runnable listener) {
            afterTick.add(listener);
        }

        @Override
        public void beforeExtract(Runnable listener) {
            beforeExtract.add(listener);
        }

        @Override
        public void afterExtract(Consumer<GuiGraphicsExtractor> listener) {
            afterExtract.add(listener);
        }

        @Override
        public void onRemove(Runnable listener) {
            onRemove.add(listener);
        }
    }
}
