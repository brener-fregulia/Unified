package unified.qol.feature.mousetweaks;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import unified.client.LoaderHooks;
import unified.client.ScreenHooks;
import unified.client.ScreenHooks.Order;

/**
 * Registers the gesture handler on container screens (mouse-tweaks-v1.md §9). The loader recreates a screen's events on
 * every init, so the handler is attached again after a resize and never twice; the gesture in progress is cancelled
 * then, so re-initializing a screen cannot replay clicks. The creative inventory is excluded (§5).
 */
public final class MouseTweaksHooks {
    private static long tick;
    private static boolean registered;

    private MouseTweaksHooks() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        // SA3.3: the same gestures over a Shulker Box shown by Inventory Tabs, carried out by Shulker Access.
        unified.qol.core.gui.InventoryGestureSettings.source(() -> {
            MouseTweaksConfig c = MouseTweaksFeature.config();
            return c == null ? null : new unified.qol.core.gui.InventoryGestureSettings(c.rmbDrag(), c.lmbCollect(),
                    c.shiftDrag(), c.wheelTransfer(), c.wheelInverted(), c.lastToFirst());
        });
        LoaderHooks.get().onTick(minecraft -> tick++);
        LoaderHooks.get().onScreenInit((minecraft, screen) -> {
            if (!(screen instanceof AbstractContainerScreen<?> container)
                    || screen instanceof CreativeModeInventoryScreen) {
                return;
            }
            // One budget per screen instance survives re-inits, so a resize cannot reset it mid-tick.
            InventoryGestures gestures = new InventoryGestures(container, BUDGETS.computeIfAbsent(container,
                    s -> new ClickBudget()));
            ScreenHooks hooks = LoaderHooks.get().screen(screen);
            hooks.allowClick(Order.NORMAL, gestures::press);
            hooks.allowDrag(Order.NORMAL, gestures::drag);
            hooks.allowRelease(Order.NORMAL, gestures::release);
            hooks.allowScroll(Order.NORMAL, (x, y, horizontal, vertical) -> gestures.scroll(x, y, vertical));
            hooks.afterTick(() -> {
                if (!minecraft.isWindowActive()) {
                    gestures.cancel(); // focus loss ends any drag; a release may never arrive
                }
            });
            hooks.onRemove(() -> {
                gestures.cancel();
                BUDGETS.remove(container);
            });
        });
    }

    private static final java.util.Map<AbstractContainerScreen<?>, ClickBudget> BUDGETS =
            new java.util.WeakHashMap<>();

    /** The client tick count, for the per-tick click budget. */
    static long tick() {
        return tick;
    }
}
