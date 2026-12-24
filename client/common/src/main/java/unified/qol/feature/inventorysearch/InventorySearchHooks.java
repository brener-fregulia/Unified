package unified.qol.feature.inventorysearch;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.HopperScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import unified.client.LoaderHooks;
import unified.client.ScreenHooks;
import unified.client.ScreenHooks.Order;
import unified.qol.core.gui.GuiContribution;
import unified.qol.core.gui.InventoryLayouts;

/**
 * Attaches Inventory Search to supported screens (inventory-search-v1.md §4, §6). The loader recreates a screen's events
 * on every init, so the listeners are registered again after a resize and never twice. Only the screen's own events
 * are used: no global keyboard or mouse hook, and nothing outside the supported container screens.
 */
public final class InventorySearchHooks {
    /** Vanilla's container width; modded subclasses with another layout get no field. */
    private static final int VANILLA_WIDTH = 176;
    private static boolean registered;

    /** Inventory Search in the shared inventory layout (MG3): its row on screens that have a search session. */
    static final InventoryLayouts.Provider PROVIDER = new InventoryLayouts.Provider() {
        @Override
        public GuiContribution contribution(AbstractContainerScreen<?> screen) {
            InventorySearchSession s = ((InventorySearchHolder) screen).qolUnified$searchSession();
            return s == null ? null : s.contribution();
        }

        @Override
        public void layoutChanged(AbstractContainerScreen<?> screen) {
            InventorySearchSession s = ((InventorySearchHolder) screen).qolUnified$searchSession();
            if (s != null && s.attachedTo(screen)) {
                s.layout();
            }
        }
    };

    private InventorySearchHooks() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        InventoryLayouts.register(PROVIDER);
        LoaderHooks.get().onScreenInit((minecraft, screen) -> {
            SearchFieldLayout.Kind kind = kind(screen);
            if (kind == null) {
                return;
            }
            var container = (AbstractContainerScreen<?>) screen;
            var holder = (InventorySearchHolder) container;
            InventorySearchSession session = holder.qolUnified$searchSession();
            if (session == null) {
                session = new InventorySearchSession(container, kind);
                holder.qolUnified$setSearchSession(session);
            }
            InventorySearchSession s = session;
            s.attach();
            ScreenHooks hooks = LoaderHooks.get().screen(screen);
            hooks.allowKey(Order.NORMAL, s::allowKey);
            hooks.beforeClick(s::beforeClick);
            hooks.afterClick(s::layout); // the recipe book button moves the container
            hooks.afterTick(s::tick);
            hooks.beforeExtract(s::beforeScreenDraw);
            hooks.onRemove(() -> holder.qolUnified$setSearchSession(null));
        });
    }

    /**
     * The supported screens: the player inventory, every 9×N chest menu (chests, barrels, Ender Chests, minecart and
     * boat chests), Shulker Boxes and hoppers. The creative inventory has its own search.
     */
    static SearchFieldLayout.Kind kind(Screen screen) {
        if (screen instanceof CreativeModeInventoryScreen || !(screen instanceof AbstractContainerScreen<?>)) {
            return null;
        }
        if (((InventorySearchHolder) screen).qolUnified$imageWidth() != VANILLA_WIDTH) {
            return null;
        }
        if (screen instanceof InventoryScreen) {
            return SearchFieldLayout.Kind.INVENTORY;
        }
        if (screen instanceof ContainerScreen || screen instanceof ShulkerBoxScreen || screen instanceof HopperScreen) {
            return SearchFieldLayout.Kind.CONTAINER;
        }
        return null;
    }
}
