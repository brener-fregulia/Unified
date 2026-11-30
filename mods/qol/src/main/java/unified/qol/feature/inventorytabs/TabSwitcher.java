package unified.qol.feature.inventorytabs;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.qol.mixin.ContainerScreenTabsAccessor;

/**
 * The switching lifecycle (inventory-tabs-v1.md §6): {@code IDLE → REQUESTED → (OPENED | FAILED) → IDLE}. At most one
 * request is in flight. A request is exactly one vanilla {@code useItemOn} on the target block, as a right-click would
 * send: no close, look or shift packet, and the current screen stays open. Only the server's own open-screen packet
 * makes a new screen; nothing is predicted. Client thread only.
 */
public final class TabSwitcher {
    /** Client ticks to wait for the server's screen before giving up (Q-IT5). */
    public static final int TIMEOUT_TICKS = 20;
    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified");

    private static BlockPos pending;
    private static ClientLevel pendingLevel;
    private static int ticksLeft;
    /** The key of the last container a tab opened, claimed by the next container screen. */
    private static BlockPos opened;
    private static long requests;

    private TabSwitcher() {
    }

    public static boolean isPending() {
        return pending != null;
    }

    static BlockPos pendingKey() {
        return pending;
    }

    /** Requests sent since start; for development tests. */
    public static long requests() {
        return requests;
    }

    /** Back to IDLE; nothing is sent. */
    public static void reset() {
        pending = null;
        pendingLevel = null;
        opened = null;
        ticksLeft = 0;
    }

    /** Once per client tick: FAILED on timeout, level change or disconnect. */
    static void tick(Minecraft mc) {
        if (pending == null) {
            return;
        }
        if (mc.player == null || mc.level == null || mc.level != pendingLevel || --ticksLeft <= 0) {
            reset();
        }
    }

    /**
     * Why a click on {@code target} would be refused now, or null when it may be sent. Re-reads the world: a target
     * that is gone, changed or out of reach is unavailable.
     */
    static Refusal refusal(Minecraft mc, AbstractContainerScreen<?> screen, TabTarget target) {
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.gameMode == null) {
            return Refusal.UNAVAILABLE;
        }
        boolean inReach = target.isPlayer() || TabDiscovery.find(mc.level, player, target.key()) != null;
        return Refusal.check(pending != null, player.containerMenu.getCarried().isEmpty(), dragging(mc, screen),
                player.isSecondaryUseActive() || mc.hasShiftDown(), player.isSpectator(), inReach);
    }

    /** {@link #refusal} without the world check, for tooltips (cheap enough to run every tick). */
    static Refusal quickRefusal(Minecraft mc, AbstractContainerScreen<?> screen) {
        LocalPlayer player = mc.player;
        if (player == null) {
            return Refusal.UNAVAILABLE;
        }
        return Refusal.check(pending != null, player.containerMenu.getCarried().isEmpty(), dragging(mc, screen),
                player.isSecondaryUseActive() || mc.hasShiftDown(), player.isSpectator(), true);
    }

    /** A vanilla quick-craft drag, or any mouse button still held (a Mouse Tweaks gesture). */
    private static boolean dragging(Minecraft mc, AbstractContainerScreen<?> screen) {
        return ((ContainerScreenTabsAccessor) screen).qolUnified$tabsQuickCrafting()
                || mc.mouseHandler.isLeftPressed() && mc.mouseHandler.isRightPressed()
                || mc.mouseHandler.isMiddlePressed();
    }

    /** A click on a tab; returns the refusal, or null when the request was sent (or the inventory opened). */
    static Refusal activate(Minecraft mc, AbstractContainerScreen<?> screen, TabTarget target) {
        Refusal refusal = refusal(mc, screen, target);
        if (refusal != null) {
            return refusal;
        }
        LocalPlayer player = mc.player;
        if (target.isPlayer()) {
            if (!(screen instanceof InventoryScreen)) {
                // As pressing Escape and then E: vanilla's close packet, then the client-only inventory screen.
                player.closeContainer();
                mc.gui.setScreen(new InventoryScreen(player));
            }
            return null;
        }
        TabTarget current = TabDiscovery.find(mc.level, player, target.key());
        BlockPos pos = current.click();
        Vec3 center = Vec3.atCenterOf(pos);
        Direction face = Direction.getApproximateNearest(player.getEyePosition().subtract(center));
        pending = current.key();
        pendingLevel = mc.level;
        ticksLeft = TIMEOUT_TICKS;
        opened = null;
        requests++;
        LOGGER.debug("Inventory Tabs: requesting the container at {}", pos);
        mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, new BlockHitResult(center, face, pos, false));
        return null;
    }

    /**
     * A container screen was just created by the server's open packet (or by the player). If a request is pending, it
     * is this request's screen: OPENED, and its key is remembered for the new screen's active tab.
     */
    static BlockPos claimOpened() {
        if (pending != null) {
            opened = pending;
            pending = null;
            pendingLevel = null;
        }
        BlockPos key = opened;
        opened = null;
        return key;
    }
}
