package unified.qol.feature.inventorytabs;

import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import unified.qol.core.gui.GuiContribution;
import unified.qol.core.gui.InventoryLayouts;

/**
 * Attaches Inventory Tabs to the player inventory, chest-type and Shulker Box screens (inventory-tabs-v1.md §5, exact
 * classes only: modded subclasses get no tabs). Fabric recreates a screen's events on every init, so listeners are
 * registered again after a resize; the session itself is kept per screen object. The tabs' row is Inventory Tabs'
 * contribution to the shared inventory layout ({@link #PROVIDER}, MG3); Inventory Tabs never reads another feature.
 */
public final class InventoryTabsHooks {
    private static final Map<Screen, InventoryTabsSession> SESSIONS = new WeakHashMap<>();
    private static boolean registered;

    /** Inventory Tabs in the shared inventory layout: its row on screens that have a tabs session. */
    static final InventoryLayouts.Provider PROVIDER = new InventoryLayouts.Provider() {
        @Override
        public GuiContribution contribution(AbstractContainerScreen<?> screen) {
            InventoryTabsSession s = SESSIONS.get(screen);
            return s == null ? null : s.contribution();
        }

        @Override
        public void layoutChanged(AbstractContainerScreen<?> screen) {
            InventoryTabsSession s = SESSIONS.get(screen);
            if (s != null && s.attachedTo(screen)) {
                s.layout();
            }
        }
    };

    private InventoryTabsHooks() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        InventoryLayouts.register(PROVIDER);
        ClientTickEvents.END_CLIENT_TICK.register(TabSwitcher::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> TabSwitcher.reset());
        ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
            if (!supported(screen)) {
                return;
            }
            var container = (AbstractContainerScreen<?>) screen;
            InventoryTabsSession session = SESSIONS.get(screen);
            if (session == null) {
                session = new InventoryTabsSession(container, screen instanceof InventoryScreen ? null
                        : openedKey(mc));
                SESSIONS.put(screen, session);
            }
            InventoryTabsSession s = session;
            s.attach();
            ScreenEvents.afterTick(screen).register(sc -> s.tick());
            ScreenEvents.remove(screen).register(sc -> SESSIONS.remove(sc));
        });
    }

    /** The session of an open screen, or null; for development game tests. */
    public static InventoryTabsSession session(Screen screen) {
        return SESSIONS.get(screen);
    }

    static boolean supported(Screen screen) {
        Class<?> c = screen.getClass();
        return c == InventoryScreen.class || c == ContainerScreen.class || c == ShulkerBoxScreen.class;
    }

    /**
     * Which container a new container screen shows: the one a tab just requested, else the supported block under the
     * crosshair (opened by hand), else none, and then the screen gets no tabs (a chest minecart, a plugin menu).
     */
    private static BlockPos openedKey(Minecraft mc) {
        BlockPos claimed = TabSwitcher.claimOpened();
        if (claimed != null) {
            return claimed;
        }
        if (mc.level != null && mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            return TabDiscovery.keyAt(mc.level, hit.getBlockPos());
        }
        return null;
    }
}
