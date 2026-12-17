package unified.qol.feature.inventorytabs;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import unified.qol.core.era.EraGui;
import unified.qol.core.era.SlotLookup;
import unified.qol.core.gui.ContainerViews;
import unified.qol.core.gui.GuiContribution;
import unified.qol.core.gui.GuiRect;
import unified.qol.core.gui.InventoryLayouts;
import unified.qol.mixin.ContainerScreenLayoutAccessor;
import unified.qol.mixin.ContainerScreenSlotsAccessor;

/**
 * Attaches Inventory Tabs to vanilla's chest-type screen (inventory-tabs-v1.md SA3.1): single, trapped and double
 * chests, barrels and Ender Chests share {@link ContainerScreen} with a 3- or 6-row chest menu; modded subclasses,
 * the player inventory and Shulker Box screens get no tabs. Fabric recreates a screen's events on every init, so
 * listeners are registered again after a resize; the session itself is kept per screen object.
 *
 * <p>Quick access: hovering a box in the parent's storage with an empty cursor shows a small tab button in the slot's
 * top-right corner. A left press on it selects the box's tab without moving the box; every other press in the slot
 * stays vanilla's. The press, its drag and its release are consumed.
 */
public final class InventoryTabsHooks {
    private static final Map<Screen, InventoryTabsSession> SESSIONS = new WeakHashMap<>();
    static final int QUICK = 8;
    private static final Set<Integer> CONSUMED = new HashSet<>();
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
        ContainerViews.install();
        ContainerViews.presenter(screen -> {
            InventoryTabsSession s = SESSIONS.get(screen);
            return InventoryTabsFeature.isActive() && s != null && s.shown();
        });
        ContainerViews.texts(notice -> Component.translatable(switch (notice) {
            case READ_ONLY_SERVER -> InventoryTabsTexts.READ_ONLY_SERVER;
            case READ_ONLY_STORAGE -> InventoryTabsTexts.READ_ONLY_STORAGE;
            case READ_ONLY_OFF -> InventoryTabsTexts.READ_ONLY_OFF;
            case BLOCKED -> InventoryTabsTexts.BLOCKED;
        }));
        ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
            if (!supported(screen)) {
                return;
            }
            var container = (AbstractContainerScreen<?>) screen;
            InventoryTabsSession session = SESSIONS.get(screen);
            if (session == null) {
                session = new InventoryTabsSession(container, parentIcon(mc));
                SESSIONS.put(screen, session);
            }
            InventoryTabsSession s = session;
            s.attach();
            ScreenEvents.afterTick(screen).register(sc -> s.tick());
            ScreenEvents.remove(screen).register(sc -> {
                SESSIONS.remove(sc);
                CONSUMED.clear();
            });
            var click = ScreenMouseEvents.allowMouseClick(screen);
            click.addPhaseOrdering(ContainerViews.PHASE, Event.DEFAULT_PHASE);
            click.register(ContainerViews.PHASE, (sc, event) -> {
                int slot = quickAt(container, event.x(), event.y());
                if (slot < 0 || event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
                    return true;
                }
                CONSUMED.add(event.button());
                ContainerViews.select(container, slot);
                s.layout();
                return false;
            });
            var drag = ScreenMouseEvents.allowMouseDrag(screen);
            drag.addPhaseOrdering(ContainerViews.PHASE, Event.DEFAULT_PHASE);
            drag.register(ContainerViews.PHASE, (sc, event, dx, dy) -> !CONSUMED.contains(event.button()));
            var release = ScreenMouseEvents.allowMouseRelease(screen);
            release.addPhaseOrdering(ContainerViews.PHASE, Event.DEFAULT_PHASE);
            release.register(ContainerViews.PHASE, (sc, event) -> !CONSUMED.remove(event.button()));
            EraGui.afterScreen(screen, (sc, g) -> drawQuick(container, g));
        });
    }

    /** The session of an open screen, or null; for development game tests. */
    public static InventoryTabsSession session(Screen screen) {
        return SESSIONS.get(screen);
    }

    static boolean supported(Screen screen) {
        return screen.getClass() == ContainerScreen.class && ((ContainerScreen) screen).getMenu() instanceof ChestMenu m
                && (m.getRowCount() == 3 || m.getRowCount() == 6);
    }

    /** The parent tab's icon: the block the player opened (under the crosshair), else a chest. Presentation only. */
    private static ItemStack parentIcon(Minecraft mc) {
        if (mc.level != null && mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            var item = mc.level.getBlockState(hit.getBlockPos()).getBlock().asItem();
            if (item != Items.AIR) {
                return new ItemStack(item);
            }
        }
        return new ItemStack(Items.CHEST);
    }

    // ---- Quick access ----

    /** The quick button's rectangle for a hovered parent box, or null (no box, a view shown, a cursor or a drag). */
    static GuiRect quickRect(AbstractContainerScreen<?> screen, double x, double y) {
        InventoryTabsSession s = SESSIONS.get(screen);
        if (s == null || !s.shown() || ContainerViews.active(screen) != null
                || !screen.getMenu().getCarried().isEmpty()
                || ((ContainerScreenSlotsAccessor) screen).qolUnified$isQuickCrafting()) {
            return null;
        }
        Slot slot = SlotLookup.at((ContainerScreenSlotsAccessor) screen, x, y);
        if (slot == null || !ContainerViews.interactive(screen, slot.index)) {
            return null;
        }
        var acc = (ContainerScreenLayoutAccessor) screen;
        return new GuiRect(acc.qolUnified$layoutLeft() + slot.x + 16 - QUICK, acc.qolUnified$layoutTop() + slot.y,
                QUICK, QUICK);
    }

    /** Development: whether the quick button would show for the menu slot's centre (game tests only). */
    public static boolean quickButtonForDevelopment(AbstractContainerScreen<?> screen, int menuSlot) {
        var acc = (ContainerScreenLayoutAccessor) screen;
        Slot slot = screen.getMenu().getSlot(menuSlot);
        return quickRect(screen, acc.qolUnified$layoutLeft() + slot.x + 8, acc.qolUnified$layoutTop() + slot.y + 8)
                != null;
    }

    /** The box slot whose quick button is under the point, or -1. */
    static int quickAt(AbstractContainerScreen<?> screen, double x, double y) {
        GuiRect r = quickRect(screen, x, y);
        if (r == null || x < r.x() || y < r.y() || x >= r.x() + r.width() || y >= r.y() + r.height()) {
            return -1;
        }
        Slot slot = SlotLookup.at((ContainerScreenSlotsAccessor) screen, x, y);
        return slot == null ? -1 : slot.index;
    }

    private static void drawQuick(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        double mx = mc.mouseHandler.getScaledXPos(mc.getWindow());
        double my = mc.mouseHandler.getScaledYPos(mc.getWindow());
        GuiRect r = quickRect(screen, mx, my);
        if (r == null) {
            return;
        }
        boolean over = quickAt(screen, mx, my) >= 0;
        g.nextStratum();
        g.fill(r.x(), r.y(), r.x() + r.width(), r.y() + r.height(), 0xFF000000);
        g.fill(r.x() + 1, r.y() + 1, r.x() + r.width() - 1, r.y() + r.height() - 1, over ? 0xFFFFFFFF : 0xFFC6C6C6);
        // A small tab mark: a raised tab over a base line.
        g.fill(r.x() + 2, r.y() + 2, r.x() + 6, r.y() + 4, 0xFF404040);
        g.fill(r.x() + 2, r.y() + 5, r.x() + 6, r.y() + 6, 0xFF404040);
        if (over) {
            g.setTooltipForNextFrame(mc.font, Component.translatable(InventoryTabsTexts.QUICK), (int) mx, (int) my);
        }
    }
}
